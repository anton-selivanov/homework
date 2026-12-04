/**
 * State + data for the comments section on detail pages (Post, Errand, Occasion).
 *
 * Fetches the comments for a given parent entity, and provides a lightweight
 * inline form to submit a new comment (EDITOR+ only). The new-comment flow is
 * fast: a textarea + Post button, pre-filled with the `[Re](...)` parent link
 * at the top.
 *
 * Mirrors the "page = view, hook = controller" convention used by
 * `usePostDetailPage`, `useErrandDetail`, etc.
 */
import { useCallback, useState } from 'react';
import { posts as postsApi } from '../../api/posts';
import { products as productsApi } from '../../api/products';
import { subjects as subjectsApi } from '../../api/subjects';
import { useUser } from '../../context/UserContext';
import { canEdit } from '../../domain/permissions';
import { useFetchResource } from '../core/useFetchResource';
import {
  buildNewPostParentUrl,
  buildReLink,
  entityPath,
  type EntityKind,
} from '../../utils/entityNav';
import { toPosts } from '../../utils/mapping/productMapping';
import type { Post, Subject } from '../../types';

/**
 * Comments are stored as posts, and a post requires a subject. When the
 * parent entity has no subject of its own, the comment falls back to the
 * first subject in the system (fetched below, gated on write access) — the
 * same rule as the legacy hardcoded first-seeded subject.
 */

export interface UseCommentsReturn {
  /** The list of comments for this parent entity (newest first). */
  comments: Post[];
  /** True while the initial fetch is in flight. */
  loading: boolean;
  /** Error from the initial fetch, if any. */
  error: Error | null;
  /** Re-fetch the comments (after submitting a new one, etc.). */
  refetch: () => void;
  /** Whether the current user can write comments (EDITOR+). */
  canWrite: boolean;
  /** The parent entity's kind ("post" | "errand" | "occasion"). */
  parentKind: EntityKind;
  /** The parent entity's id. */
  parentId: string;
  /** The pre-filled content for a new comment (the `[Re](...)` link + blank line). */
  newCommentPrefix: string;
  /** The default title for a new comment ("Re: <parent title>"). */
  defaultCommentTitle: string;
  /** The parent's subject id (inherited by the new comment). */
  parentSubjectId?: string;
  /** The parent's title (for the default comment title). */
  parentTitle?: string;
  /** Submit a new comment via the lightweight inline form. */
  handlePostComment: (body: string) => Promise<void>;
  /** Submit a reply to a specific comment (inline reply form). */
  handleReplyToComment: (commentId: string, body: string) => Promise<void>;
  /** Delete a comment by id. */
  handleDeleteComment: (commentId: string) => Promise<void>;
  /** True while a new comment is being submitted. */
  posting: boolean;
  /** Error from the last comment submission (cleared on next attempt). */
  postError: string | null;
  /** Dismiss the post error. */
  dismissPostError: () => void;
  /** URL for the full post editor (heavyweight flow). */
  fullEditorUrl: string;
}

/**
 * Drives the comments section: fetches comments for the given parent and
 * provides a lightweight submit form.
 */
export function useComments(
  parentKind: EntityKind,
  parentId: string,
  parentTitle?: string,
  parentSubjectId?: string,
): UseCommentsReturn {
  const { role } = useUser();
  const canWrite = canEdit(role);

  // The comment's subject fallback (the first subject — a post requires one)
  // only matters to writers, so the fetch is gated on write access.
  const { data: rawSubjects } = useFetchResource<Subject[]>(() => subjectsApi.getSubjects(), [], {
    enabled: canWrite,
  });
  const fallbackSubjectId = (rawSubjects ?? [])[0]?.id;

  const newCommentPrefix = buildReLink(parentKind, parentId);
  const defaultCommentTitle = parentTitle ? `Re: ${parentTitle}` : 'Comment';
  const fullEditorUrl = buildNewPostParentUrl(parentKind, parentId);

  // The read travels the 5-table product API (refactor plan step 5.3, the comment
  // slice): the comment rows are `?kind=post` rows whose body links to the parent —
  // the server returns them top-level + nested, oldest first — narrowed to the legacy
  // `Post` shape by the shared `toPosts` adapter (the `legacyId` bridge re-binds the
  // ids the write path still travels). Writes (create/reply/delete) stay on the
  // legacy posts endpoints; the read self-heals the mirror, so the refetch picks
  // them up.
  const {
    data: rawComments,
    loading,
    error,
    refetch,
  } = useFetchResource(async () => {
    const page = await productsApi.getComments(parentKind, parentId);
    return toPosts(page.items, [], { includeComments: true });
  }, [parentKind, parentId]);
  const comments = rawComments ?? [];

  const [posting, setPosting] = useState(false);
  const [postError, setPostError] = useState<string | null>(null);

  const dismissPostError = useCallback(() => setPostError(null), []);

  const handlePostComment = useCallback(
    async (body: string) => {
      const content = newCommentPrefix + '\n\n' + body.trim();
      const title = defaultCommentTitle;
      const subjectId = parentSubjectId ?? fallbackSubjectId;
      setPosting(true);
      setPostError(null);
      try {
        if (subjectId == null) throw new Error('No subject available for the comment');
        await postsApi.createPost(title, content, subjectId);
        refetch();
      } catch (e: unknown) {
        setPostError(e instanceof Error ? e.message : 'Failed to post comment');
      } finally {
        setPosting(false);
      }
    },
    [newCommentPrefix, defaultCommentTitle, parentSubjectId, fallbackSubjectId, refetch],
  );

  const handleReplyToComment = useCallback(
    async (commentId: string, body: string) => {
      const content = `[Re](${entityPath('post', commentId)})\n\n` + body.trim();
      const title = parentTitle ? `Re: ${parentTitle}` : 'Reply';
      const subjectId = parentSubjectId ?? fallbackSubjectId;
      setPosting(true);
      setPostError(null);
      try {
        if (subjectId == null) throw new Error('No subject available for the comment');
        await postsApi.createPost(title, content, subjectId);
        refetch();
      } catch (e: unknown) {
        setPostError(e instanceof Error ? e.message : 'Failed to reply');
      } finally {
        setPosting(false);
      }
    },
    [parentTitle, parentSubjectId, fallbackSubjectId, refetch],
  );

  const handleDeleteComment = useCallback(
    async (commentId: string) => {
      setPosting(true);
      setPostError(null);
      try {
        await postsApi.deletePost(commentId);
        refetch();
      } catch (e: unknown) {
        setPostError(e instanceof Error ? e.message : 'Failed to delete comment');
      } finally {
        setPosting(false);
      }
    },
    [refetch],
  );

  return {
    comments,
    loading,
    error,
    refetch,
    canWrite,
    parentKind,
    parentId,
    newCommentPrefix,
    defaultCommentTitle,
    parentSubjectId,
    parentTitle,
    handlePostComment,
    handleReplyToComment,
    handleDeleteComment,
    posting,
    postError,
    dismissPostError,
    fullEditorUrl,
  };
}

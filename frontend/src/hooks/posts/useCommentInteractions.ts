/**
 * View model (controller) for the comments section — the "page = view, hook =
 * controller" layer between the presentational `CommentSection` / `CommentThread`
 * and the data hook `useComments`.
 *
 * Owns the *interaction* state that previously lived inline in `CommentSection`
 * (the new-comment text, the single open reply form + its text, the delete
 * target, the post-action scroll-restore), the derived thread structure and
 * branch colors, and the submit/edit handlers (delegating the network calls to
 * `useComments`). Keeping it here means the two comment components stay
 * presentational — matching every other domain in the app.
 */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useComments } from './useComments';
import { assignBranchColors, groupComments } from '../../utils/commentThreads';
import type { EntityKind } from '../../utils/entityNav';
import type { Comment } from '../../types';

export interface UseCommentInteractionsOptions {
  /** The parent entity's kind: "post" | "errand" | "occasion". */
  parentKind: EntityKind;
  /** The parent entity's id. */
  parentId: string;
  /** The parent's title (for the default comment title). */
  parentTitle?: string;
  /** The parent's subject id (inherited by new comments). */
  parentSubjectId?: string;
}

export interface UseCommentInteractionsReturn {
  // ── data (from useComments) ─────────────────────────────────────────────
  comments: Comment[];
  loading: boolean;
  error: Error | null;
  canWrite: boolean;
  posting: boolean;
  postError: string | null;
  fullEditorUrl: string;
  // ── derived thread structure ────────────────────────────────────────────
  topLevel: Comment[];
  repliesByParent: Map<string, Comment[]>;
  /** Connector color per branch id (assigned in pre-order) for the replies container. */
  branchColors: Map<string, string>;
  // ── new-comment form ────────────────────────────────────────────────────
  body: string;
  setBody: (value: string) => void;
  handlePost: () => Promise<void>;
  // ── reply interaction (a single open reply form at a time) ──────────────
  replyToId: string | null;
  replyBody: string;
  replyRef: React.RefObject<HTMLTextAreaElement | null>;
  setReplyBody: (value: string) => void;
  handleToggleReply: (commentId: string) => void;
  handleReply: () => Promise<void>;
  // ── delete ──────────────────────────────────────────────────────────────
  deleteTarget: Comment | null;
  setDeleteTarget: (comment: Comment | null) => void;
  confirmDelete: () => void;
  // ── edit + error ────────────────────────────────────────────────────────
  onEditComment: (id: string) => void;
  dismissPostError: () => void;
}

export function useCommentInteractions(
  options: UseCommentInteractionsOptions,
): UseCommentInteractionsReturn {
  const { parentKind, parentId, parentTitle, parentSubjectId } = options;
  const navigate = useNavigate();

  const {
    comments,
    loading,
    error,
    canWrite,
    posting,
    postError,
    fullEditorUrl,
    handlePostComment,
    handleReplyToComment,
    handleDeleteComment,
    dismissPostError,
  } = useComments(parentKind, parentId, parentTitle, parentSubjectId);

  // Refs + interaction state (declared up front; the handlers below close over them).
  const replyRef = useRef<HTMLTextAreaElement | null>(null);
  // Saved scroll offset, restored once after the comments list changes.
  const savedScrollY = useRef(-1);

  const [body, setBody] = useState('');
  const [replyToId, setReplyToId] = useState<string | null>(null);
  const [replyBody, setReplyBody] = useState('');
  const [deleteTarget, setDeleteTarget] = useState<Comment | null>(null);

  /** Submit the new top-level comment (preserving the scroll position). */
  const handlePost = useCallback(async () => {
    if (!body.trim()) return;
    savedScrollY.current = window.scrollY;
    await handlePostComment(body);
    setBody('');
  }, [body, handlePostComment]);

  /** Open the one reply form for `commentId` (or close the current one). */
  const handleToggleReply = useCallback(
    (commentId: string) => {
      const opening = replyToId !== commentId;
      setReplyToId(opening ? commentId : null);
      setReplyBody('');
      if (opening) requestAnimationFrame(() => replyRef.current?.focus());
    },
    [replyToId],
  );

  /** Submit the currently-open reply (preserving the scroll position). */
  const handleReply = useCallback(async () => {
    if (replyToId == null || !replyBody.trim()) return;
    savedScrollY.current = window.scrollY;
    await handleReplyToComment(replyToId, replyBody);
    setReplyToId(null);
    setReplyBody('');
  }, [replyToId, replyBody, handleReplyToComment]);

  /** Confirm the pending delete (closes immediately; the delete fires in background). */
  const confirmDelete = useCallback(() => {
    if (deleteTarget) {
      savedScrollY.current = window.scrollY;
      void handleDeleteComment(deleteTarget.id);
      setDeleteTarget(null);
    }
  }, [deleteTarget, handleDeleteComment]);

  /** Open a comment in the full post editor (a comment is a post). */
  const onEditComment = useCallback((id: string) => navigate(`/posts/${id}?edit=1`), [navigate]);

  // Derived thread structure + branch colors (pure, memoized).
  const thread = useMemo(() => groupComments(comments, parentId), [comments, parentId]);
  const branchColors = useMemo(() => assignBranchColors(thread), [thread]);
  const { topLevel, repliesByParent } = thread;

  // After the comments list updates (post/reply/delete), restore the scroll.
  useEffect(() => {
    if (savedScrollY.current >= 0) {
      const y = savedScrollY.current;
      savedScrollY.current = -1;
      requestAnimationFrame(() => window.scrollTo({ top: y }));
    }
  }, [comments]);

  return {
    comments,
    loading,
    error,
    canWrite,
    posting,
    postError,
    fullEditorUrl,
    topLevel,
    repliesByParent,
    branchColors,
    body,
    setBody,
    handlePost,
    replyToId,
    replyBody,
    replyRef,
    setReplyBody,
    handleToggleReply,
    handleReply,
    deleteTarget,
    setDeleteTarget,
    confirmDelete,
    onEditComment,
    dismissPostError,
  };
}

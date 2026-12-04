/**
 * Form state + submit orchestration for creating/editing a post.
 *
 * Pulls the non-UI concerns out of `components/post-editor/PostEditorForm.tsx`
 * so the form can stay presentational (JSX only). Owns:
 *   - the title / subject fields,
 *   - the "load an existing post into the form" effect,
 *   - the save flow (delegated to the media manager's `persistPost`),
 *   - the `saving` / `saveError` / `mediaUploadLoading` flags.
 *
 * The markdown body itself is NOT owned here — it lives in `MediaContentContext`
 * (the single source of truth for the editor). We seed it on load (when editing)
 * and read it back at submit time, but we do not re-expose it: consumers should
 * read `content` / `setContent` from `useMediaContent()` directly.
 *
 * Media lifecycle is intentionally NOT here — it lives in `usePostMediaManager`.
 * The caller passes that manager in, and we invoke `persistPost` from `save`.
 *
 * ADR: this split (title/subject + save here; content in `MediaContentContext`;
 * media in the manager) is deliberate and load-bearing — the editor's markdown
 * is shared with the media layer, so it must live in one place both can read.
 * Read `ARCHITECTURE.md` → "ADR — why editor content lives in
 * MediaContentContext" before merging any of the three concerns together.
 *
 * Naming mirrors `useOccasionForm`: `saving`, `saveError`, `canSave`, `handleSave`.
 */
import { useState, useEffect, useCallback } from 'react';
import type { Post, Subject } from '../../types';
import type { UsePostMediaManagerReturn } from './usePostMediaManager';
import { useMediaContent } from '../../context/MediaContentContext';
import { useFormLifecycle } from '../core/useFormLifecycle';
import type { FormLifecycle } from '../core/useFormLifecycle';

export interface UsePostFormReturn extends FormLifecycle {
  title: string;
  setTitle: (value: string) => void;
  subjectId: string;
  setSubjectId: (value: string) => void;
  mediaUploadLoading: boolean;
  isEditing: boolean;
  /** Form save handler — validates and persists via the media manager. */
  handleSave: (event?: React.FormEvent) => void;
}

export function usePostForm(
  post: Post | null | undefined,
  subjects: Subject[],
  mediaManager: UsePostMediaManagerReturn,
  /** Fires after a successful save; `createdPostId` is the new post's id or `null` (edit). */
  onSuccess: (createdPostId: string | null) => void,
  /** Pre-fill the title (create mode only). */
  defaultTitle?: string,
  /** Pre-fill the subject (create mode only). */
  defaultSubjectId?: string,
): UsePostFormReturn {
  // Stable callback extracted from the manager — avoids depending on the
  // whole manager object (which is a fresh reference every render).
  const persistPost = mediaManager.persistPost;
  const reloadPostMedia = mediaManager.server.reload;
  // Content is shared via MediaContentContext so the media layer (delete /
  // alt-text / insert-at-cursor) can read and rewrite it without receiving it
  // as threaded props or arguments.
  const { content } = useMediaContent();
  const [title, setTitle] = useState('');
  const [subjectId, setSubjectId] = useState<string>('');
  const [mediaUploadLoading, setMediaUploadLoading] = useState(false);
  const { saving, saveError, setValidationError, clearErrors, executeSave } = useFormLifecycle({
    defaultErrorMessage: 'Failed to save post',
  });

  // Seed title + subject when editing. The subject fallback (name → id) depends
  // on `subjects`, which may load after the editor mounts, so this stays an
  // effect keyed on both. Content is seeded via `MediaContentProvider`'s
  // `initialContent` prop.
  useEffect(() => {
    if (!post) {
      // Create mode: apply defaults if provided.
      if (defaultTitle) setTitle(defaultTitle);
      if (defaultSubjectId != null) setSubjectId(defaultSubjectId);
      return;
    }
    setTitle(post.title);
    // Prefer the authoritative id; fall back to name lookup.
    if (post.subjectId != null) {
      setSubjectId(post.subjectId);
    } else {
      const found = subjects.find((s) => s.name === post.subjectName);
      if (found) setSubjectId(found.id);
    }
  }, [post, subjects, defaultTitle, defaultSubjectId]);

  // Reload the post's server-side media when editing — kept in its own effect
  // (keyed on the post, not subjects) so a late `subjects` load doesn't trigger
  // a redundant media refetch.
  useEffect(() => {
    if (post) reloadPostMedia(post.id);
  }, [post, reloadPostMedia]);

  const handleSave = useCallback(
    (event?: React.FormEvent) => {
      event?.preventDefault();
      // Re-entry guard: saves can now also come from a top-bar button outside
      // this form's submit `Button` (no `disabled` state to stop a double click),
      // so never stack a second save in flight.
      if (saving) return;
      clearErrors();

      // Validation that used to live in the save button's `disabled` state
      // (`canSave`) — keep it here so any submit path is equally guarded.
      if (title.trim().length === 0) {
        setValidationError('Please enter a title');
        return;
      }
      if (subjectId === '') {
        setValidationError('Please select a subject');
        return;
      }
      if (content.trim().length === 0) {
        setValidationError('Please enter some content');
        return;
      }

      let createdPostId: string | null = null;
      // Fire-and-forget: `handleSave` is the sync `(event?) => void` of the
      // shared form-hook contract — `executeSave` owns the async save flow and
      // the `saving` flag, so callers never await the save.
      void executeSave(
        async () => {
          createdPostId = await persistPost({
            title,
            content,
            subjectId,
            postId: post?.id ?? null,
            onUploadProgress: setMediaUploadLoading,
          });
        },
        () => {
          onSuccess(createdPostId);
          setMediaUploadLoading(false);
        },
      );
    },
    [
      post,
      content,
      title,
      subjectId,
      saving,
      persistPost,
      onSuccess,
      clearErrors,
      setValidationError,
      executeSave,
    ],
  );

  return {
    title,
    setTitle,
    subjectId,
    setSubjectId,
    saving,
    saveError,
    clearErrors,
    mediaUploadLoading,
    isEditing: Boolean(post),
    canSave: !saving && !mediaUploadLoading && title.trim().length > 0 && content.trim().length > 0,
    handleSave,
  };
}

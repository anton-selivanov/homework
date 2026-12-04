/**
 * State + data orchestration for the Post detail page (`/posts/:id`).
 *
 * Owns the post fetch (`useFetchResource`), the inline edit mode (driven by
 * the `?edit=1` URL param — the same deep link the list page's ✏️ and the
 * comments section use), the subject fetch that powers the editor, the delete
 * flow (`useConfirmDelete`), and the back navigation. The page stays thin and
 * presentational — the same shape as `useErrandDetail` / `useQuizDetail`
 * (a controller hook the page renders against), so the post domain now
 * follows the same "page = view, hook = controller" convention as the rest
 * of the app.
 */
import { useCallback } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { posts } from '../../api/posts';
import { subjects as subjectsApi } from '../../api/subjects';
import type { Post, Subject } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useConfirmDelete } from '../core/useConfirmDelete';
import { useBack } from '../core/useBack';
import { useUser } from '../../context/UserContext';
import { canEdit } from '../../domain/permissions';
import { entityPath } from '../../utils/entityNav';

export interface UsePostDetailPageReturn {
  /** The post id from the route (empty when the route has no valid id). */
  postId: string;
  // Post + fetch state
  post: Post | null;
  loading: boolean;
  loadError: Error | null;
  /** True once loaded (no error) and the post does not exist. */
  notFound: boolean;
  refetch: () => void;
  // Permissions + edit mode
  /** True for EDITOR/ADMIN (drives the edit/delete controls + subject fetch). */
  editable: boolean;
  /** Whether the inline editor is open (the URL carries `?edit=1`). */
  editing: boolean;
  /**
   * Open the inline editor — pushes `?edit=1`, so a "back" (browser or the ←
   * button) first returns to the post's view, then on to the list.
   */
  openEditor: () => void;
  /** Close the editor (the form's "Cancel") — strips `?edit=1` in place. */
  handleEditorCancel: () => void;
  /** Close the editor + refetch the saved post (the form's "onSuccess"). */
  handleEditorSuccess: () => void;
  /** Options for the editor's subject select. */
  subjects: Subject[];
  // Delete flow
  deleteOpen: boolean;
  requestDelete: () => void;
  cancelDelete: () => void;
  handleConfirmDelete: () => Promise<void>;
  deleting: boolean;
  deleteError: string;
  dismissDeleteError: () => void;
  // Navigation
  handleBack: () => void;
}

export function usePostDetailPage(postId: string | undefined): UsePostDetailPageReturn {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { role } = useUser();
  const editable = canEdit(role);
  const idValid = postId != null && postId !== '';

  const {
    data: post,
    loading,
    error,
    refetch,
  } = useFetchResource<Post | null>(
    async () => (await posts.getPostById(postId ?? '')) ?? null,
    [postId],
    { enabled: idValid },
  );

  // Inline edit mode is driven by the `?edit=1` URL param (the same deep
  // link the list page's ✏️ and the comments section use) — the URL is the
  // single source of truth. Opening the editor pushes a history entry, so
  // "back" (browser or the ← button) first returns to the post's view, then
  // on to the list. A refresh keeps the editor open (the param survives).
  const editing = editable && searchParams.get('edit') === '1';
  const postPath = entityPath('post', postId ?? '');

  const openEditor = useCallback(() => {
    if (!editing) navigate(`${postPath}?edit=1`);
  }, [editing, navigate, postPath]);

  // Close the editor in place (strip the param without adding history), so a
  // subsequent "back" goes straight to the page the post was opened from.
  const closeEditor = useCallback(() => {
    navigate(postPath, { replace: true });
  }, [navigate, postPath]);

  // Subjects power the editor's select; only EDITOR+ can edit, so gate the
  // fetch on that (mirrors the list page).
  const { data: rawSubjects } = useFetchResource<Subject[]>(() => subjectsApi.getSubjects(), [], {
    enabled: editable,
  });
  const subjects = rawSubjects ?? [];

  const handleBack = useBack();

  // Delete flow: confirm → delete → navigate back to the posts list.
  const {
    confirm: deleteOpen,
    request: requestDelete,
    cancel: cancelDelete,
    confirmDelete: handleConfirmDelete,
    deleting,
    deleteError,
    dismissError: dismissDeleteError,
  } = useConfirmDelete({
    canDelete: idValid,
    onDelete: async () => {
      await posts.deletePost(postId ?? '');
    },
    onSuccess: () => navigate('/'),
    defaultErrorMessage: 'Failed to delete post',
  });

  return {
    postId: postId ?? '',
    post,
    loading,
    loadError: error,
    notFound: !loading && !error && post === null,
    refetch,
    editable,
    editing,
    openEditor,
    handleEditorCancel: closeEditor,
    handleEditorSuccess: () => {
      closeEditor();
      refetch();
    },
    subjects,
    deleteOpen,
    requestDelete,
    cancelDelete,
    handleConfirmDelete,
    deleting,
    deleteError,
    dismissDeleteError,
    handleBack,
  };
}

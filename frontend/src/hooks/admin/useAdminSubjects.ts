/**
 * State + orchestration for the admin subjects page (admin-only).
 *
 * Owns the subject list (via `useFetchResource`) and the delete-confirmation
 * flow (creation/editing live on the EditSubject page) — keeping
 * `pages/AdminSubjects.tsx` presentational (JSX only), mirroring the
 * `useAdminUsers` pattern. Mutations go through
 * `api/subjects.ts` (EDITOR+ on the backend; the route is admin-only).
 */
import { useCallback, useMemo, useState } from 'react';
import { subjects as subjectsApi } from '../../api/subjects';
import type { Subject } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useConfirmDelete } from '../core/useConfirmDelete';

export interface UseAdminSubjectsReturn {
  // List
  subjects: Subject[];
  loading: boolean;
  listError: string;
  refetch: () => void;
  // Delete flow
  deleteTarget: Subject | null;
  requestDelete: (subject: Subject) => void;
  cancelDelete: () => void;
  deleteMessage: string;
  deleteError: string;
  deleteSaving: boolean;
  clearDeleteErrors: () => void;
  handleConfirmDelete: () => Promise<void>;
}

export function useAdminSubjects(): UseAdminSubjectsReturn {
  const {
    data: rawSubjects,
    loading,
    error: listError,
    refetch,
  } = useFetchResource(() => subjectsApi.getSubjects(), []);
  const subjects = useMemo(
    () =>
      (rawSubjects ?? [])
        .slice()
        .sort(
          (a, b) => (a.orderNumber ?? 0) - (b.orderNumber ?? 0) || a.name.localeCompare(b.name),
        ),
    [rawSubjects],
  );

  // ----- Delete flow (the shared `useConfirmDelete` idiom; the dialog is
  // driven by `deleteTarget`) -----
  const [deleteTarget, setDeleteTarget] = useState<Subject | null>(null);
  const [deleteMessage, setDeleteMessage] = useState('');
  const {
    confirmDelete: handleConfirmDelete,
    deleting: deleteSaving,
    deleteError,
    dismissError: clearDeleteError,
  } = useConfirmDelete({
    canDelete: deleteTarget != null,
    defaultErrorMessage: 'Failed to delete subject',
    onDelete: async () => {
      if (deleteTarget) {
        await subjectsApi.deleteSubject(deleteTarget.id);
        refetch();
      }
    },
    onSuccess: () => {
      if (deleteTarget) setDeleteMessage(`Subject "${deleteTarget.name}" deleted`);
      setDeleteTarget(null);
    },
  });

  const clearDeleteErrors = useCallback(() => {
    setDeleteMessage('');
    clearDeleteError();
  }, [clearDeleteError]);

  const requestDelete = useCallback(
    (subject: Subject) => {
      setDeleteTarget(subject);
      clearDeleteErrors();
    },
    [clearDeleteErrors],
  );

  const cancelDelete = useCallback(() => {
    setDeleteTarget(null);
  }, []);

  return {
    subjects,
    loading,
    listError: listError?.message ?? '',
    refetch,
    deleteTarget,
    requestDelete,
    cancelDelete,
    deleteMessage,
    deleteError,
    deleteSaving,
    clearDeleteErrors,
    handleConfirmDelete,
  };
}

/**
 * Form state + save for the edit-subject page (`/admin/subjects/:id`).
 *
 * Loads the subject by id (`useFetchResource`), edits name/description/color/
 * parent, and saves via `subjectsApi.updateSubject`. On success the `onSaved`
 * callback fires (the page navigates back to the subjects list). Mirrors the
 * `useQuizNew` shape (local validation + `useFormLifecycle`).
 */
import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { useParams } from 'react-router-dom';
import { subjects as subjectsApi } from '../../api/subjects';
import type { Subject } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useFormLifecycle } from '../core/useFormLifecycle';
import { useConfirmDelete } from '../core/useConfirmDelete';

const DEFAULT_COLOR = '#3b82f6';

export interface UseEditSubjectReturn {
  /** True while the subject is being fetched. */
  loading: boolean;
  /** Load error message (a non-404 failure, e.g. 500) — empty when none. */
  loadError: string;
  /** True once loaded (no error) and the subject does not exist (404). */
  notFound: boolean;
  name: string;
  setName: (value: string) => void;
  description: string;
  setDescription: (value: string) => void;
  color: string;
  setColor: (value: string) => void;
  parent: boolean;
  setParent: (value: boolean) => void;
  saving: boolean;
  saveError: string;
  clearErrors: () => void;
  canSave: boolean;
  handleSave: (event?: FormEvent) => void;
  /** True on `/admin/subjects/new` (no id) — save creates instead of updates. */
  isCreate: boolean;
  /** Delete flow (confirm dialog state lives here, like `useAdminSubjects`). */
  deleteTarget: string | null;
  requestDelete: () => void;
  cancelDelete: () => void;
  deleteSaving: boolean;
  deleteError: string;
  dismissDeleteError: () => void;
  handleConfirmDelete: () => Promise<void>;
}

export function useEditSubject(onSaved: () => void): UseEditSubjectReturn {
  const params = useParams<{ id: string }>();
  const id = params.id ?? '';
  // `/admin/subjects/new` has no id segment: empty form, no fetch, save = create.
  const isCreate = params.id == null;

  const {
    data: subject,
    loading,
    error: loadError,
  } = useFetchResource<Subject | null>(
    async () => (await subjectsApi.getSubjectById(id)) ?? null,
    [id],
    { enabled: id !== '' },
  );
  // A missing subject (404) is a state, not a failure — `getSubjectById` now
  // resolves `undefined` on 404 (the shared fetch-by-id contract), so a valid
  // non-404 error is the only thing that sets `loadError`.
  const notFound = !loading && !loadError && subject === null;

  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [color, setColor] = useState(DEFAULT_COLOR);
  const [parent, setParent] = useState(false);

  // Seed the form once the subject has loaded.
  useEffect(() => {
    if (!subject) return;
    setName(subject.name);
    setDescription(subject.description ?? '');
    setColor(subject.color ?? DEFAULT_COLOR);
    setParent(Boolean(subject.parent));
  }, [subject]);

  const { saving, saveError, setValidationError, clearErrors, executeSave } = useFormLifecycle({
    defaultErrorMessage: 'Failed to save subject',
  });

  // ----- Delete flow (the shared `useConfirmDelete` idiom; the dialog is
  // driven by `deleteTarget`) -----
  const [deleteTarget, setDeleteTarget] = useState<string | null>(null);
  const {
    confirmDelete: handleConfirmDelete,
    deleting: deleteSaving,
    deleteError,
    dismissError: dismissDeleteError,
  } = useConfirmDelete({
    canDelete: !isCreate && id !== '',
    defaultErrorMessage: 'Failed to delete subject',
    onDelete: async () => {
      if (id !== '') await subjectsApi.deleteSubject(id);
    },
    onSuccess: onSaved, // navigate back to the subjects list
  });

  const requestDelete = useCallback(() => {
    if (isCreate) return;
    dismissDeleteError();
    setDeleteTarget(subject?.name ?? 'this subject');
  }, [isCreate, subject, dismissDeleteError]);

  const cancelDelete = useCallback(() => {
    setDeleteTarget(null);
  }, []);

  const handleSave = useCallback(
    (event?: FormEvent) => {
      event?.preventDefault();
      if (saving) return;
      if (!isCreate && id === '') return;
      const trimmed = name.trim();
      if (!trimmed) {
        setValidationError('Name is required');
        return;
      }
      setValidationError('');
      void executeSave(async () => {
        if (isCreate) {
          await subjectsApi.createSubject(trimmed, description || undefined, color, parent);
        } else {
          await subjectsApi.updateSubject(id, trimmed, description || undefined, color, parent);
        }
      }, onSaved);
    },
    [
      id,
      saving,
      name,
      description,
      color,
      parent,
      isCreate,
      setValidationError,
      executeSave,
      onSaved,
    ],
  );

  return {
    loading,
    loadError: loadError?.message ?? '',
    notFound,
    name,
    setName,
    description,
    setDescription,
    color,
    setColor,
    parent,
    setParent,
    saving,
    saveError,
    clearErrors,
    canSave: Boolean(name.trim()) && !saving,
    handleSave,
    isCreate,
    deleteTarget,
    requestDelete,
    cancelDelete,
    deleteSaving,
    deleteError,
    dismissDeleteError,
    handleConfirmDelete,
  };
}

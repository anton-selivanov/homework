/**
 * State + data orchestration for the Quiz list page (`/quiz`).
 *
 * Loads the quizzes and owns the delete flow. The page stays presentational
 * (JSX only), mirroring the `usePostsPage` → `Completed` split.
 *
 * The reads (refactor plan step 5.3, first page re-point slice) travel the 5-table
 * product API — the quizzes are the `kind=quiz` rows, the badges resolve against the
 * `kind=subject` rows — and the `utils/mapping/` adapter narrows the raw rows
 * into the page's `Quiz`/`Subject` shapes (the legacy ids come from the backend's
 * `legacyId` bridge, so the delete + navigation below still travel the legacy
 * endpoints unchanged). The staff-scale list is fetched in one page (the same idiom
 * as the errand list).
 */
import { useMemo, useState } from 'react';
import { quiz } from '../../api/quiz';
import { products } from '../../api/products';
import type { Quiz, Subject } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useConfirmDelete } from '../core/useConfirmDelete';
import { toQuizzes, toSubjects } from '../../utils/mapping/productMapping';

export interface UseQuizListReturn {
  quizzes: Quiz[];
  loading: boolean;
  loadError: Error | null;
  refetch: () => void;
  /** All subjects (the `kind=subject` product rows) — lets the card's subject badge
   *  use the subject's own color. */
  subjects: Subject[];
  // Delete flow
  deleteTarget: Quiz | null;
  setDeleteTarget: (q: Quiz | null) => void;
  deleteError: string;
  dismissDeleteError: () => void;
  deleting: boolean;
  handleConfirmDelete: () => Promise<void>;
}

export function useQuizList(): UseQuizListReturn {
  // The quiz rows (one page — the staff-scale list, same idiom as the errand list);
  // the subject rows the badges resolve against (fire-and-forget, like before).
  const {
    data: rawQuizPage,
    loading,
    error,
    refetch,
  } = useFetchResource(() => products.getProducts('quiz', undefined, 0, 100), []);
  const { data: rawSubjectPage } = useFetchResource(
    () => products.getProducts('subject', undefined, 0, 100),
    [],
  );
  const quizzes = useMemo(
    () => toQuizzes(rawQuizPage?.items ?? [], rawSubjectPage?.items ?? []),
    [rawQuizPage, rawSubjectPage],
  );
  const subjects = useMemo(() => toSubjects(rawSubjectPage?.items ?? []), [rawSubjectPage]);

  const [deleteTarget, setDeleteTarget] = useState<Quiz | null>(null);

  // Delete flow: the shared confirm → delete → success/failure idiom (the
  // dialog is driven by `deleteTarget`).
  const {
    confirmDelete: handleConfirmDelete,
    deleting,
    deleteError,
    dismissError: dismissDeleteError,
  } = useConfirmDelete({
    canDelete: deleteTarget != null,
    defaultErrorMessage: 'Failed to delete quiz',
    onDelete: async () => {
      if (deleteTarget) {
        await quiz.deleteQuiz(deleteTarget.id);
        refetch();
      }
    },
    onSuccess: () => setDeleteTarget(null),
  });

  return {
    quizzes,
    loading,
    loadError: error,
    refetch,
    subjects,
    deleteTarget,
    setDeleteTarget,
    deleteError,
    dismissDeleteError,
    deleting,
    handleConfirmDelete,
  };
}

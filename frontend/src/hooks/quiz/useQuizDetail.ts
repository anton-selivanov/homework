/**
 * State + data orchestration for the Quiz detail page (`/quiz/:id`).
 *
 * Loads the quiz + its questions and owns the delete-question flow. The inline
 * "Edit quiz" form (title + subject) is delegated to the shared
 * `useQuizForm` (so create and edit share one implementation — the same
 * principle as `useErrandForm`) and re-exposed here for the page. `handleRevert`
 * is the shared form's `reset`, which re-seeds the fields from the loaded quiz.
 */
import { useState } from 'react';
import type { FormEvent } from 'react';
import { quiz } from '../../api/quiz';
import type { Quiz, Question, Subject } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useConfirmDelete } from '../core/useConfirmDelete';
import { useQuizForm } from './useQuizForm';
import type { FormLifecycle } from '../core/useFormLifecycle';

interface QuizBundle {
  quiz: Quiz | null;
  questions: Question[];
}

export interface UseQuizDetailReturn extends FormLifecycle {
  // Loaded quiz + questions + fetch state
  quiz: Quiz | null;
  questions: Question[];
  loading: boolean;
  loadError: Error | null;
  refetch: () => void;
  // Edit quiz (title + subject) — re-exposed from `useQuizForm`
  // (`saving` / `canSave` / `clearErrors` / `handleSave` come from `FormLifecycle`).
  subjects: Subject[];
  title: string;
  setTitle: (value: string) => void;
  subjectId: string;
  setSubjectId: (value: string) => void;
  saving: boolean;
  saveError: string;
  clearErrors: () => void;
  canSave: boolean;
  handleSave: (event?: FormEvent) => void;
  handleRevert: () => void;
  // Delete question
  deleteTarget: Question | null;
  setDeleteTarget: (q: Question | null) => void;
  deleteError: string;
  dismissDeleteError: () => void;
  deleting: boolean;
  handleConfirmDelete: () => Promise<void>;
}

export function useQuizDetail(quizId: string): UseQuizDetailReturn {
  const { data, loading, error, refetch } = useFetchResource<QuizBundle>(
    async () => {
      // `quizEntity` (not `quiz`) so this local never shadows the `quiz` API.
      const [quizEntity, questions] = await Promise.all([
        quiz.getQuiz(quizId),
        quiz.getQuestions(quizId),
      ]);
      return { quiz: quizEntity ?? null, questions };
    },
    [quizId],
    { enabled: quizId !== '' },
  );

  const quizData = data?.quiz ?? null;
  const questions = data?.questions ?? [];

  // The inline "Edit quiz" form (title + subject) lives in the shared
  // `useQuizForm` (so create and edit share one implementation); on save
  // it refetches the quiz + questions.
  const form = useQuizForm({ quizEntity: quizData, onSaved: () => refetch() });

  // Delete a question (confirm → delete → reload quiz + questions) — the shared
  // `useConfirmDelete` idiom (the dialog is driven by `deleteTarget`).
  const [deleteTarget, setDeleteTarget] = useState<Question | null>(null);
  const {
    confirmDelete: handleConfirmDelete,
    deleting,
    deleteError,
    dismissError: dismissDeleteError,
  } = useConfirmDelete({
    canDelete: deleteTarget != null,
    defaultErrorMessage: 'Failed to delete question',
    onDelete: async () => {
      if (deleteTarget) {
        await quiz.deleteQuestion(deleteTarget.id);
        refetch();
      }
    },
    onSuccess: () => setDeleteTarget(null),
  });

  return {
    quiz: quizData,
    questions,
    loading,
    loadError: error,
    refetch,
    subjects: form.subjects,
    title: form.title,
    setTitle: form.setTitle,
    subjectId: form.subjectId,
    setSubjectId: form.setSubjectId,
    saving: form.saving,
    saveError: form.saveError,
    clearErrors: form.clearErrors,
    canSave: form.canSave,
    handleSave: form.handleSave,
    handleRevert: form.reset,
    deleteTarget,
    setDeleteTarget,
    deleteError,
    dismissDeleteError,
    deleting,
    handleConfirmDelete,
  };
}

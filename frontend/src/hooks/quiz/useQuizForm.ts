/**
 * Shared form logic for creating AND editing a quiz (title + subject).
 *
 * This is the single source of truth for the quiz create/edit form so the two
 * paths can't drift — the same principle as `useErrandForm` (create + edit
 * over one hook):
 *   - Create: `/quiz/new` (`useQuizNew` delegates here with `quizEntity: null`).
 *   - Edit:   the inline "Edit quiz" form on `/quiz/:id` (`useQuizDetail`
 *             delegates here with the loaded quiz entity).
 *
 * The backend requires a subject on create (`@NotNull` on `subjectId`) and
 * the DB column is `NOT NULL`, so `subjectId` is required on both create and
 * edit (editing can change it, never clear it). `onSaved` fires with the
 * created quiz's id (create) or `null` (edit) so the create page can
 * navigate to the new quiz.
 *
 * Note: the option is named `quizEntity` (not `quiz`) so the local never
 * shadows the imported `quiz` API client.
 */
import { useState, useCallback } from 'react';
import type { FormEvent } from 'react';
import { quiz } from '../../api/quiz';
import { subjects as subjectsApi } from '../../api/subjects';
import type { Quiz, Subject } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useFormLifecycle } from '../core/useFormLifecycle';
import { useSeedWhenLoaded } from '../core/useSeedWhenLoaded';
import type { FormLifecycle } from '../core/useFormLifecycle';

export interface UseQuizFormOptions {
  /** The quiz entity to edit (update), or `null`/`undefined` to create. */
  quizEntity?: Quiz | null;
  /**
   * Called after a successful save with the created quiz id (create) or
   * `null` (edit). Omit to keep the form (e.g. the detail page, which just
   * refetches).
   */
  onSaved?: (createdQuizId: string | null) => void;
}

export interface UseQuizFormReturn extends FormLifecycle {
  /** Options for the subject picker. */
  subjects: Subject[];
  title: string;
  setTitle: (value: string) => void;
  /** The quiz's subject id, or `''` when none is selected. */
  subjectId: string;
  setSubjectId: (value: string) => void;
  /** True when editing an existing quiz (false = create). */
  isEditing: boolean;
  /** Discard unsaved edits — re-seed from `quizEntity` (edit) or reset to create defaults. */
  reset: () => void;
}

export function useQuizForm(options: UseQuizFormOptions = {}): UseQuizFormReturn {
  const { quizEntity, onSaved } = options;
  const isEditing = Boolean(quizEntity);

  // Subjects power the subject picker; a failure here is non-fatal.
  const { data: rawSubjects } = useFetchResource<Subject[]>(() => subjectsApi.getSubjects(), []);
  const subjects = rawSubjects ?? [];

  const [title, setTitle] = useState('');
  const [subjectId, setSubjectId] = useState<string>('');

  // Edit: seed title + subject from the quiz once it loads (async, so the
  // useState initializers ran with `null`). No-op for create (stays `''`).
  useSeedWhenLoaded(quizEntity, (q) => {
    setTitle(q.title);
    setSubjectId(q.subjectId);
  });

  const { saving, saveError, setValidationError, clearErrors, executeSave } = useFormLifecycle({
    defaultErrorMessage: 'Failed to save quiz',
  });

  const handleSave = useCallback(
    (event?: FormEvent) => {
      event?.preventDefault();
      if (saving) return;
      const t = title.trim();
      if (!t) {
        setValidationError('Give the quiz a title.');
        return;
      }
      // Subject is required (create and edit — the DB column is NOT NULL).
      if (subjectId === '') {
        setValidationError('Give the quiz a subject.');
        return;
      }
      setValidationError('');
      void executeSave(async () => {
        if (quizEntity?.id != null) {
          await quiz.updateQuiz(quizEntity.id, {
            title: t,
            // Required and validated above — the quiz keeps its subject (a
            // change is fine, clearing it no longer is).
            subjectId,
          });
          onSaved?.(null);
        } else {
          // Create: a subject is required — validated above, so `subjectId`
          // is a `string` here and satisfies `QuizCreatePayload`.
          const created = await quiz.createQuiz({ title: t, subjectId });
          onSaved?.(created.id);
        }
      });
    },
    [saving, title, subjectId, quizEntity, setValidationError, executeSave, onSaved],
  );

  const reset = useCallback(() => {
    if (quizEntity) {
      setTitle(quizEntity.title);
      setSubjectId(quizEntity.subjectId);
    } else {
      setTitle('');
      setSubjectId('');
    }
    clearErrors();
  }, [quizEntity, clearErrors]);

  return {
    subjects,
    title,
    setTitle,
    subjectId,
    setSubjectId,
    saving,
    saveError,
    clearErrors,
    canSave: Boolean(title.trim()) && subjectId !== '' && !saving,
    isEditing,
    handleSave,
    reset,
  };
}

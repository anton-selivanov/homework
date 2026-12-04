/**
 * Form state + save for creating a quiz (`/quiz/new`).
 *
 * Thin wrapper over the shared `useQuizForm`, so the create and edit
 * flows share one form implementation (the same principle as `useErrandForm`,
 * used by both `ErrandCreator` and `ErrandDetail`). This create-only variant
 * passes `quiz: null` and reports the created quiz's id via
 * `onCreated(quizId)` so the page can navigate to the new quiz's detail page.
 */
import { useQuizForm } from './useQuizForm';
import type { UseQuizFormReturn } from './useQuizForm';

/** `useQuizForm`'s return — kept as a name so the create page reads clearly. */
export type UseQuizNewReturn = UseQuizFormReturn;

export function useQuizNew(onCreated: (quizId: string) => void): UseQuizFormReturn {
  return useQuizForm({
    quizEntity: null,
    onSaved: (createdId) => {
      if (createdId != null) onCreated(createdId);
    },
  });
}

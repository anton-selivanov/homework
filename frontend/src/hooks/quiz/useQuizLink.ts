/**
 * Quiz-link state + action for a QUIZ errand (link / re-link a quiz).
 *
 * Extracted out of `components/quiz/QuizSection` so that presentational
 * component holds no data or action logic — the app's "no business logic in
 * components" rule (see `components/README.md`). It fetches the quiz-picker
 * list only when the viewer may link (not sealed), owns the selected quiz id,
 * the in-flight guard, the "linked" flag, and the shared `useActionError`
 * channel. `QuizSection` renders the summary + Take/Retake + this link form.
 *
 * Mirrors the contract of the other form-ish hooks (`saving` → `linking`,
 * `saveError` → `linkError`), so `QuizSection` drives it the same way it
 * drives any of them.
 */
import { useState, useCallback } from 'react';
import { quiz } from '../../api/quiz';
import type { Quiz } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useActionError } from '../core/useActionError';

export interface UseQuizLinkOptions {
  /**
   * When `false` (the viewer is the sealed assignee), the quiz list is not
   * fetched and the caller will not render the link form.
   */
  enabled: boolean;
  /**
   * The errand's subject. When set, the picker is limited to quizzes in the same
   * subject — the backend rejects any cross-subject link, so the UI shouldn't offer
   * one. Omit (or leave `undefined`/`null`) when the errand has no subject.
   */
  subjectId?: string | null;
  /** The currently linked quiz id (seeds the picker); `null`/`undefined` when none. */
  initialQuizId?: string | null;
  /** Called after a successful link so the caller can refresh the errand. */
  onLinked?: () => void;
}

export interface UseQuizLinkReturn {
  /** The quiz-picker options (empty until loaded, or when disabled). */
  quizzes: Quiz[];
  /** The selected quiz id; `''` means "none selected yet". */
  quizId: string;
  setQuizId: (value: string) => void;
  /** True while a link/re-link request is in flight (guards double-clicks). */
  linking: boolean;
  /** User-friendly link failure message (see `useActionError`), `''` when none. */
  linkError: string;
  /** Dismiss the link error (e.g. from the banner's close button). */
  clearLinkError: () => void;
  /** `true` after a successful link (drives the "Quiz linked." banner). */
  justLinked: boolean;
  /**
   * Link / re-link the selected quiz. Resolves `true` on success, `false` on
   * failure (or a no-op when nothing is selected / already in flight).
   */
  link: () => Promise<boolean>;
}

export function useQuizLink(
  errandId: string,
  { enabled, subjectId, initialQuizId, onLinked }: UseQuizLinkOptions,
): UseQuizLinkReturn {
  // The quiz picker is only needed when the viewer may link — skip the fetch
  // entirely when sealed (the assignee never links a quiz).
  const { data } = useFetchResource<Quiz[]>(() => quiz.getQuizzes(), [], { enabled });
  // Quizzes are scoped to the errand's subject: only offer banks in that subject
  // (the backend would reject any other link). No subject on the errand → no filter.
  const quizzes =
    subjectId == null ? (data ?? []) : (data ?? []).filter((q) => q.subjectId === subjectId);

  const [quizId, setQuizId] = useState<string>(initialQuizId ?? '');
  const [linking, setLinking] = useState(false);
  const [justLinked, setJustLinked] = useState(false);
  const {
    error: linkError,
    clear: clearLinkError,
    run,
  } = useActionError('Could not link the quiz');

  const link = useCallback(async (): Promise<boolean> => {
    if (quizId === '' || linking) return false;
    setLinking(true);
    setJustLinked(false);
    const success = await run(async () => {
      await quiz.linkQuiz(errandId, { quizId });
    });
    setLinking(false);
    if (success) {
      setJustLinked(true);
      onLinked?.();
    }
    return success;
  }, [quizId, linking, errandId, onLinked, run]);

  return { quizzes, quizId, setQuizId, linking, linkError, clearLinkError, justLinked, link };
}

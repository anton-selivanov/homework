/**
 * State + data orchestration for the "Take a quiz" page (`/quiz/take/:errandId`).
 *
 * Fetches the sanitized questions (no answer key) and lets the user answer each
 * one — CHOICE = multi-select of the option labels, TEXT = free text. Submitting
 * posts the answers for server-side scoring. The answer key is never sent to the
 * client (TEXT keywords are withheld, CHOICE scores are hidden), so scoring
 * cannot be faked.
 *
 * The answer state is a single `Record<string, QuestionAnswer>` (one
 * discriminated-union answer per question, `types/quiz`). The per-type maps the
 * presentational components consume (`choices` / `textAnswers` / `orders` /
 * `matches` / `sortPlacements`) are projections of it, and the per-type setters
 * are thin wrappers over one `setAnswer` primitive — one source of truth, one
 * seeding/reset path.
 *
 * `useFetchResource` runs REAL (loading the questions); the answer state is local.
 * Submitting is an action, so it goes through the shared `useActionError`.
 */
import { useState, useCallback, useMemo, useEffect } from 'react';
import { quiz } from '../../api/quiz';
import type {
  ChoiceAnswer,
  MatchAnswer,
  OrderAnswer,
  QuestionAnswer,
  QuestionTake,
  SortAnswer,
  TextAnswer,
} from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useActionError } from '../core/useActionError';
import { buildAnswerPayloads } from '../../utils/quiz/quizAnswerBuilder';

export interface UseTakeQuizReturn {
  questions: QuestionTake[];
  loading: boolean;
  loadError: Error | null;
  /** Selected option labels per question id (CHOICE only). */
  choices: Record<string, string[]>;
  toggleChoice: (questionId: string, option: string) => void;
  /** Free-text answer per question id (TEXT only). */
  textAnswers: Record<string, string>;
  setTextAnswer: (questionId: string, value: string) => void;
  /** The student's ordered item sequence per question id (ORDER only), seeded from the
   *  (shuffled) options the server sent. */
  orders: Record<string, string[]>;
  /** Swap an ORDER item with its neighbor so the student can build their sequence. */
  moveOrderItem: (questionId: string, index: number, direction: -1 | 1) => void;
  /** MATCH: the pairs the student made, keyed by question id (a left text mapped to its chosen right text). */
  matches: Record<string, Record<string, string>>;
  /** Pair a MATCH left item with a right item (replacing any prior link on either side). */
  setMatch: (questionId: string, left: string, right: string) => void;
  /** Remove a MATCH left item pairing. */
  unmatch: (questionId: string, left: string) => void;
  /** Clear all MATCH pairs for a question. */
  clearMatches: (questionId: string) => void;
  /** SORT: the cards the student placed, keyed by question id (a card text mapped to its chosen area). */
  sortPlacements: Record<string, Record<string, string>>;
  /** Place a SORT card into an area (a card lives in exactly one place — re-placing moves it). */
  placeCard: (questionId: string, card: string, area: string) => void;
  /** Return a SORT card to the stack. */
  unplaceCard: (questionId: string, card: string) => void;
  /** Clear all SORT placements for a question (every card back to the stack). */
  clearSort: (questionId: string) => void;
  /** True once every question has an answer and we're ready to submit. */
  canSubmit: boolean;
  submitting: boolean;
  submitError: string;
  clearSubmitError: () => void;
  /** Submit the answers; resolves `true` on success. */
  submit: () => Promise<boolean>;
  /** Reset all answers (e.g. after a successful submit or when leaving). ORDER
   *  questions re-seed to a fresh (server-shuffled) presentation sequence, so a
   *  retake starts as it did the first time. */
  resetAnswers: () => void;
}

export interface UseTakeQuizOptions {
  /**
   * Whether the questions fetch runs. Defaults to "the errand id is finite" —
   * a host can pass `false` to hold the load (e.g. until a quiz is linked).
   */
  enabled?: boolean;
}

export function useTakeQuiz(errandId: string, options: UseTakeQuizOptions = {}): UseTakeQuizReturn {
  const { data, loading, error } = useFetchResource<QuestionTake[]>(
    () => quiz.takeQuestions(errandId),
    [errandId],
    { enabled: options.enabled ?? errandId !== '' },
  );
  const questions = useMemo(() => data ?? [], [data]);

  // The one answers state — a discriminated-union answer per question id.
  // (Replaces five parallel per-type maps: one source of truth, and seeding /
  // reset / submit all touch exactly this one slice.)
  const [answers, setAnswers] = useState<Record<string, QuestionAnswer>>({});
  const [submitting, setSubmitting] = useState(false);
  const {
    error: submitError,
    clear: clearSubmitError,
    run,
  } = useActionError('Could not submit the quiz');

  // The single write primitive: replace one question's answer. Returning the
  // current value (or `undefined`) is a no-op — the state reference is
  // preserved, so a rejected update re-renders nothing.
  const setAnswer = useCallback(
    (
      questionId: string,
      update: (current: QuestionAnswer | undefined) => QuestionAnswer | undefined,
    ) => {
      setAnswers((prev) => {
        const next = update(prev[questionId]);
        if (next === undefined || next === prev[questionId]) return prev;
        return { ...prev, [questionId]: next };
      });
    },
    [],
  );

  // ORDER questions start as a complete (shuffled-by-server) permutation, so seed each
  // question's working sequence from its options exactly once, when the questions load.
  useEffect(() => {
    setAnswers((prev) => {
      let changed = false;
      const next = { ...prev };
      for (const q of questions) {
        if (q.type === 'ORDER' && !(q.id in next)) {
          next[q.id] = { type: 'ORDER', order: [...q.options] };
          changed = true;
        }
      }
      return changed ? next : prev;
    });
  }, [questions]);

  // Per-type setters — thin wrappers over `setAnswer`: each reads the current
  // answer (when it is this type), applies the mutation, and writes it back.
  const toggleChoice = useCallback(
    (questionId: string, option: string) => {
      setAnswer(questionId, (cur) => {
        const current = cur?.type === 'CHOICE' ? cur.choices : [];
        const next = current.includes(option)
          ? current.filter((o) => o !== option)
          : [...current, option];
        return { type: 'CHOICE', choices: next };
      });
    },
    [setAnswer],
  );

  const moveOrderItem = useCallback(
    (questionId: string, index: number, direction: -1 | 1) => {
      setAnswer(questionId, (cur) => {
        const current = cur?.type === 'ORDER' ? cur.order : null;
        if (current == null) return cur; // no working sequence yet — no-op
        const target = index + direction;
        if (target < 0 || target >= current.length) return cur;
        const next = [...current];
        [next[index], next[target]] = [next[target], next[index]];
        return { type: 'ORDER', order: next };
      });
    },
    [setAnswer],
  );

  const setTextAnswer = useCallback(
    (questionId: string, value: string) => {
      setAnswer(questionId, () => ({ type: 'TEXT', text: value }));
    },
    [setAnswer],
  );

  const setMatch = useCallback(
    (questionId: string, left: string, right: string) => {
      setAnswer(questionId, (cur) => {
        const current = { ...(cur?.type === 'MATCH' ? cur.matches : {}) };
        delete current[left];
        for (const l of Object.keys(current)) {
          if (current[l] === right) delete current[l];
        }
        current[left] = right;
        return { type: 'MATCH', matches: current };
      });
    },
    [setAnswer],
  );
  const unmatch = useCallback(
    (questionId: string, left: string) => {
      setAnswer(questionId, (cur) => {
        if (cur?.type !== 'MATCH') return cur;
        const current = { ...cur.matches };
        delete current[left];
        return { type: 'MATCH', matches: current };
      });
    },
    [setAnswer],
  );
  const clearMatches = useCallback(
    (questionId: string) => {
      setAnswer(questionId, () => ({ type: 'MATCH', matches: {} }));
    },
    [setAnswer],
  );

  const placeCard = useCallback(
    (questionId: string, card: string, area: string) => {
      setAnswer(questionId, (cur) => {
        const current = { ...(cur?.type === 'SORT' ? cur.placements : {}) };
        current[card] = area;
        return { type: 'SORT', placements: current };
      });
    },
    [setAnswer],
  );
  const unplaceCard = useCallback(
    (questionId: string, card: string) => {
      setAnswer(questionId, (cur) => {
        if (cur?.type !== 'SORT') return cur;
        const current = { ...cur.placements };
        delete current[card];
        return { type: 'SORT', placements: current };
      });
    },
    [setAnswer],
  );
  const clearSort = useCallback(
    (questionId: string) => {
      setAnswer(questionId, () => ({ type: 'SORT', placements: {} }));
    },
    [setAnswer],
  );

  // Per-type views the presentational components consume — projections of the
  // single answers state (stable references across renders that don't change
  // it, per the hooks' "stable leaf references" convention).
  const choices = useMemo(
    () =>
      projectAnswers(
        answers,
        (a): a is ChoiceAnswer => a.type === 'CHOICE',
        (a) => a.choices,
      ),
    [answers],
  );
  const textAnswers = useMemo(
    () =>
      projectAnswers(
        answers,
        (a): a is TextAnswer => a.type === 'TEXT',
        (a) => a.text,
      ),
    [answers],
  );
  const orders = useMemo(
    () =>
      projectAnswers(
        answers,
        (a): a is OrderAnswer => a.type === 'ORDER',
        (a) => a.order,
      ),
    [answers],
  );
  const matches = useMemo(
    () =>
      projectAnswers(
        answers,
        (a): a is MatchAnswer => a.type === 'MATCH',
        (a) => a.matches,
      ),
    [answers],
  );
  const sortPlacements = useMemo(
    () =>
      projectAnswers(
        answers,
        (a): a is SortAnswer => a.type === 'SORT',
        (a) => a.placements,
      ),
    [answers],
  );

  const answerComplete = (q: QuestionTake): boolean => {
    const a = answers[q.id];
    switch (q.type) {
      case 'CHOICE':
        return a?.type === 'CHOICE' && a.choices.length > 0;
      case 'ORDER':
        // A full permutation is always present (seeded from the shuffled options).
        return a?.type === 'ORDER' && a.order.length > 0;
      case 'MATCH':
        return a?.type === 'MATCH' && Object.keys(a.matches).length > 0;
      case 'SORT':
        return a?.type === 'SORT' && Object.keys(a.placements).length > 0;
      default:
        // TEXT
        return a?.type === 'TEXT' && a.text.trim().length > 0;
    }
  };

  const canSubmit =
    !loading &&
    !error &&
    questions.length > 0 &&
    !submitting &&
    questions.every((q) => answerComplete(q));

  const submit = useCallback(async (): Promise<boolean> => {
    if (submitting) return false;
    setSubmitting(true);
    try {
      const payloads = buildAnswerPayloads(questions, answers);
      return await run(async () => {
        await quiz.submitQuiz(errandId, payloads);
      });
    } finally {
      setSubmitting(false);
    }
  }, [submitting, questions, answers, errandId, run]);

  const resetAnswers = useCallback(() => {
    // Clear every answer. ORDER questions re-seed to a fresh (server-shuffled)
    // sequence: the seed effect only runs when the questions themselves change,
    // so a retake (same questions, cleared answers) is given its working
    // sequence here.
    setAnswers(() => {
      const next: Record<string, QuestionAnswer> = {};
      for (const q of questions) {
        if (q.type === 'ORDER') next[q.id] = { type: 'ORDER', order: [...q.options] };
      }
      return next;
    });
  }, [questions]);

  return {
    questions,
    loading,
    loadError: error,
    choices,
    toggleChoice,
    textAnswers,
    setTextAnswer,
    orders,
    moveOrderItem,
    matches,
    setMatch,
    unmatch,
    clearMatches,
    sortPlacements,
    placeCard,
    unplaceCard,
    clearSort,
    canSubmit,
    submitting,
    submitError,
    clearSubmitError,
    submit,
    resetAnswers,
  };
}

/**
 * Project the answers state down to one question type — the per-type views the
 * presentational components consume (e.g. every CHOICE answer →
 * `Record<qid, string[]>`). Pure, so the projections stay testable with the
 * hook's tests.
 */
function projectAnswers<T extends QuestionAnswer, V>(
  answers: Record<string, QuestionAnswer>,
  is: (a: QuestionAnswer) => a is T,
  pick: (a: T) => V,
): Record<string, V> {
  const out: Record<string, V> = {};
  for (const [id, a] of Object.entries(answers)) {
    if (is(a)) out[id] = pick(a as T);
  }
  return out;
}

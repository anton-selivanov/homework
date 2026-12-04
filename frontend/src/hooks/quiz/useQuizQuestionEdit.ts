/**
 * Form state + save for creating / editing a single quiz question.
 *
 * Create: `/quiz/:quizId/question/new`. Edit: `/quiz/:quizId/question/:qid/edit`.
 * In edit mode it loads the question (from the quiz's question list) and seeds
 * the form; when the id isn't found it reports `notFound` so the page can show
 * a friendly state instead of navigating imperatively.
 */
import { useState, useCallback } from 'react';
import type { FormEvent } from 'react';
import { quiz } from '../../api/quiz';
import type {
  Question,
  QuestionOption,
  QuizQuestionType,
  ScorerStrategy,
  MatchPair,
} from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useFormLifecycle } from '../core/useFormLifecycle';
import type { FormLifecycle } from '../core/useFormLifecycle';
import { useSeedWhenLoaded } from '../core/useSeedWhenLoaded';
import { validateQuestion, buildQuestionPayload, clamp01 } from '../../utils/quiz/quizValidation';

export interface UseQuizQuestionEditOptions {
  quizId: string;
  isNew: boolean;
  /** The question id when editing; `undefined` in create mode. */
  questionId: string | undefined;
  /** Called after a successful save (the page navigates from here). */
  onSaved: () => void;
}

export interface UseQuizQuestionEditReturn extends FormLifecycle {
  loading: boolean;
  loadError: Error | null;
  /** True in edit mode when the question no longer exists. */
  notFound: boolean;
  prompt: string;
  setPrompt: (value: string) => void;
  type: QuizQuestionType;
  setType: (value: QuizQuestionType) => void;
  /** The scored items (CHOICE options / TEXT keywords / ORDER items in correct order),
   *  each with a 0–1 weight (ignored for ORDER — the list order is the answer key). */
  items: QuestionOption[];
  setItemText: (index: number, value: string) => void;
  setItemScore: (index: number, value: number) => void;
  addItem: () => void;
  removeItem: (index: number) => void;
  /** Swap an item with its neighbor (ORDER: reorder the correct sequence). */
  moveItem: (index: number, direction: -1 | 1) => void;
  scorerStrategy: ScorerStrategy;
  setScorerStrategy: (value: ScorerStrategy) => void;
  /** MATCH: the correct pairs (the answer key). */
  pairs: MatchPair[];
  setPairLeft: (index: number, value: string) => void;
  setPairRight: (index: number, value: string) => void;
  addPair: () => void;
  removePair: (index: number) => void;
  handleSave: (event?: FormEvent) => void;
  /** Discards unsaved edits: restores the form defaults and clears any errors. */
  reset: () => void;
}

const DEFAULT_ITEMS: QuestionOption[] = [
  { text: '', score: 1 },
  { text: '', score: 1 },
];

const DEFAULT_PAIRS: MatchPair[] = [
  { left: '', right: '' },
  { left: '', right: '' },
];

export function useQuizQuestionEdit({
  quizId,
  isNew,
  questionId,
  onSaved,
}: UseQuizQuestionEditOptions): UseQuizQuestionEditReturn {
  // Edit mode: load the single question (`null` when it no longer exists).
  const {
    data: question,
    loading,
    error,
  } = useFetchResource<Question | null>(
    async () => (await quiz.getQuestions(quizId)).find((q) => q.id === questionId) ?? null,
    [quizId, questionId],
    { enabled: !isNew && quizId !== '' && questionId != null },
  );

  const notFound = !isNew && !loading && !error && question === null;

  const [prompt, setPrompt] = useState('');
  const [type, setTypeState] = useState<QuizQuestionType>('CHOICE');
  const [items, setItems] = useState<QuestionOption[]>(DEFAULT_ITEMS);
  const [scorerStrategy, setScorerStrategy] = useState<ScorerStrategy>('PARTIAL_CREDIT');
  const [pairs, setPairs] = useState<MatchPair[]>(DEFAULT_PAIRS);

  // ORDER and SORT don't support BEST_PICK (best pick is meaningless for a sequence or a
  // placement set), so switching the type in fixes the strategy to keep the form always
  // valid.
  const setType = useCallback(
    (value: QuizQuestionType) => {
      setTypeState(value);
      if ((value === 'ORDER' || value === 'SORT') && scorerStrategy === 'BEST_PICK') {
        setScorerStrategy('PARTIAL_CREDIT');
      }
    },
    [scorerStrategy],
  );

  // Seed the form from the loaded question exactly once (the load is async, so
  // `useState(initial)` can't see the value at first mount).
  useSeedWhenLoaded(question, (q) => {
    setPrompt(q.prompt);
    setType(q.type);
    setItems(
      q.options?.length ? q.options.map((o) => ({ text: o.text, score: o.score })) : DEFAULT_ITEMS,
    );
    setPairs(
      q.matchPairs?.length
        ? q.matchPairs.map((pr) => ({ left: pr.left, right: pr.right }))
        : DEFAULT_PAIRS,
    );
    setScorerStrategy(q.scorerStrategy ?? 'PARTIAL_CREDIT');
  });

  const setItemText = useCallback((index: number, value: string) => {
    setItems((prev) => prev.map((it, i) => (i === index ? { ...it, text: value } : it)));
  }, []);
  const setItemScore = useCallback((index: number, value: number) => {
    setItems((prev) => prev.map((it, i) => (i === index ? { ...it, score: clamp01(value) } : it)));
  }, []);
  const addItem = useCallback(() => setItems((prev) => [...prev, { text: '', score: 1 }]), []);
  const removeItem = useCallback((index: number) => {
    setItems((prev) => prev.filter((_, i) => i !== index));
  }, []);
  const moveItem = useCallback((index: number, direction: -1 | 1) => {
    setItems((prev) => {
      const target = index + direction;
      if (target < 0 || target >= prev.length) return prev;
      const next = [...prev];
      [next[index], next[target]] = [next[target], next[index]];
      return next;
    });
  }, []);

  const setPairLeft = useCallback((index: number, value: string) => {
    setPairs((prev) => prev.map((p, i) => (i === index ? { ...p, left: value } : p)));
  }, []);
  const setPairRight = useCallback((index: number, value: string) => {
    setPairs((prev) => prev.map((p, i) => (i === index ? { ...p, right: value } : p)));
  }, []);
  const addPair = useCallback(() => {
    setPairs((prev) => [...prev, { left: '', right: '' }]);
  }, []);
  const removePair = useCallback((index: number) => {
    setPairs((prev) => prev.filter((_, i) => i !== index));
  }, []);

  const { saving, saveError, setValidationError, clearErrors, executeSave } = useFormLifecycle({
    defaultErrorMessage: 'Failed to save question',
  });

  const handleSave = useCallback(
    (event?: FormEvent) => {
      event?.preventDefault();
      if (saving) return;

      const result = validateQuestion(prompt, type, items, pairs, scorerStrategy);
      if (!result.valid) {
        setValidationError(result.error!);
        return;
      }

      const payload = buildQuestionPayload(prompt, type, result);
      setValidationError('');
      void executeSave(async () => {
        if (isNew) {
          await quiz.createQuestion(quizId, payload);
        } else if (questionId != null) {
          await quiz.updateQuestion(questionId, payload);
        }
      }, onSaved);
    },
    [
      saving,
      prompt,
      type,
      items,
      pairs,
      scorerStrategy,
      isNew,
      quizId,
      questionId,
      setValidationError,
      executeSave,
      onSaved,
    ],
  );

  const reset = useCallback(() => {
    setPrompt('');
    setType('CHOICE');
    setItems(DEFAULT_ITEMS);
    setPairs(DEFAULT_PAIRS);
    setScorerStrategy('PARTIAL_CREDIT');
    clearErrors();
  }, [clearErrors, setType]);

  return {
    loading,
    loadError: error,
    notFound,
    prompt,
    setPrompt,
    type,
    setType,
    items,
    setItemText,
    setItemScore,
    addItem,
    removeItem,
    moveItem,
    pairs,
    setPairLeft,
    setPairRight,
    addPair,
    removePair,
    scorerStrategy,
    setScorerStrategy,
    saving,
    saveError,
    clearErrors,
    canSave:
      Boolean(prompt.trim()) &&
      (type === 'MATCH' || type === 'SORT'
        ? pairs.filter((pr) => pr.left.trim() && pr.right.trim()).length >= 2
        : items.some((it) => it.text.trim())) &&
      !saving,
    handleSave,
    reset,
  };
}

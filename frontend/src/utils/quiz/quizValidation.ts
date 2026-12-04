/**
 * Pure validation + normalization for quiz question forms.
 *
 * Extracted from `hooks/quiz/useQuizQuestionEdit` so the rules are
 * unit-testable without a render tree. The hook's `handleSave` delegates
 * to `validateQuestion` and applies the returned `options` / `matchPairs`
 * to the API payload.
 */
import type {
  QuestionOption,
  MatchPair,
  QuizQuestionType,
  ScorerStrategy,
  QuestionCreatePayload,
} from '../../types';

const clamp01 = (n: number): number => (Number.isFinite(n) ? Math.min(1, Math.max(0, n)) : 0);

/** Clamp a score to the valid 0–1 range (exported for the form hook's input setter). */
export { clamp01 };

/** The result of validating a question form's field state. */
export interface QuestionValidationResult {
  /** True when the question is valid and ready to save. */
  valid: boolean;
  /** The user-facing error message (`undefined` when `valid` is true). */
  error?: string;
  /** Normalized options (present for CHOICE / TEXT / ORDER; empty for MATCH / SORT). */
  options: QuestionOption[];
  /** Normalized pairs (present for MATCH / SORT; empty for other types). */
  matchPairs: MatchPair[];
  /** The scorer strategy to persist. */
  scorerStrategy: ScorerStrategy;
}

/**
 * Validate and normalize a quiz question's form fields.
 *
 * Rules per type:
 * - **CHOICE**: ≥ 2 non-empty options; `ALL_OR_NOTHING` needs a 1.0 option.
 * - **TEXT**: ≥ 1 non-empty keyword.
 * - **ORDER**: ≥ 2 non-empty items (weights normalized to 1.0).
 * - **MATCH**: ≥ 2 complete pairs (both sides non-empty).
 * - **SORT**: ≥ 2 complete pairs AND ≥ 2 distinct areas.
 *
 * All types: prompt must be non-empty.
 */
export function validateQuestion(
  prompt: string,
  type: QuizQuestionType,
  items: QuestionOption[],
  pairs: MatchPair[],
  scorerStrategy: ScorerStrategy,
): QuestionValidationResult {
  const p = prompt.trim();
  if (!p) {
    return {
      valid: false,
      error: 'Give the question a prompt.',
      options: [],
      matchPairs: [],
      scorerStrategy,
    };
  }

  // ── MATCH / SORT: validated on pairs ──────────────────────────────────────
  if (type === 'MATCH' || type === 'SORT') {
    const validPairs = pairs
      .map((pr) => ({ left: pr.left.trim(), right: pr.right.trim() }))
      .filter((pr) => pr.left && pr.right);

    if (validPairs.length < 2) {
      return {
        valid: false,
        error:
          type === 'SORT'
            ? 'A sort question needs at least two complete card → area pairs.'
            : 'A match question needs at least two complete pairs.',
        options: [],
        matchPairs: [],
        scorerStrategy,
      };
    }

    if (type === 'SORT' && new Set(validPairs.map((pr) => pr.right)).size < 2) {
      return {
        valid: false,
        error: 'A sort question needs at least two distinct areas to sort into.',
        options: [],
        matchPairs: [],
        scorerStrategy,
      };
    }

    return { valid: true, options: [], matchPairs: validPairs, scorerStrategy };
  }

  // ── CHOICE / TEXT / ORDER: validated on items ─────────────────────────────
  const valid = items
    .map((it) => ({ text: it.text.trim(), score: clamp01(it.score) }))
    .filter((it) => it.text);

  if (valid.length === 0) {
    return {
      valid: false,
      error:
        type === 'CHOICE'
          ? 'A multiple-choice question needs at least two options.'
          : type === 'ORDER'
            ? 'An order question needs at least two items.'
            : 'Add at least one keyword.',
      options: [],
      matchPairs: [],
      scorerStrategy,
    };
  }

  if ((type === 'CHOICE' || type === 'ORDER') && valid.length < 2) {
    return {
      valid: false,
      error:
        type === 'CHOICE'
          ? 'A multiple-choice question needs at least two options.'
          : 'An order question needs at least two items.',
      options: [],
      matchPairs: [],
      scorerStrategy,
    };
  }

  if (
    type !== 'ORDER' &&
    scorerStrategy === 'ALL_OR_NOTHING' &&
    !valid.some((it) => it.score >= 1)
  ) {
    return {
      valid: false,
      error: 'An all-or-nothing question needs at least one fully-correct (1.0) option.',
      options: [],
      matchPairs: [],
      scorerStrategy,
    };
  }

  // ORDER scores by sequence, not by item weight — normalize the weights to a
  // neutral 1.0 so the stored key stays clean.
  const options = type === 'ORDER' ? valid.map((it) => ({ text: it.text, score: 1 })) : valid;

  return { valid: true, options, matchPairs: [], scorerStrategy };
}

/**
 * Build a `QuestionCreatePayload` from validated question fields.
 *
 * Thin wrapper so the caller doesn't need to know the payload shape:
 * MATCH / SORT carry `matchPairs` (with empty `options`); the others carry
 * `options` (with `matchPairs` omitted).
 */
export function buildQuestionPayload(
  prompt: string,
  type: QuizQuestionType,
  validated: QuestionValidationResult,
): QuestionCreatePayload {
  const base: QuestionCreatePayload = {
    prompt: prompt.trim(),
    type,
    options: validated.options,
    scorerStrategy: validated.scorerStrategy,
  };
  if (type === 'MATCH' || type === 'SORT') {
    base.matchPairs = validated.matchPairs;
  }
  return base;
}

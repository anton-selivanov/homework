/**
 * Pure builder: turn the student's answers into the `QuizAnswerPayload[]` the
 * API expects.
 *
 * Extracted from `hooks/quiz/useTakeQuiz` so the serialization rules (per-type
 * JSON shapes) are unit-testable without a render tree. The answers are the
 * hook's single `Record<string, QuestionAnswer>` (one discriminated-union
 * answer per question id, `types/quiz`).
 *
 * - **CHOICE**: JSON array of the selected option texts.
 * - **ORDER**:  JSON array of the item texts in the student's chosen order.
 * - **MATCH**:  JSON array of `[left, right]` pairs.
 * - **SORT**:   JSON array of `[card, area]` pairs.
 * - **TEXT**:   the free-text answer, trimmed.
 */
import type { QuestionAnswer, QuestionTake, QuizAnswerPayload } from '../../types';

/**
 * Build the `QuizAnswerPayload[]` for submission.
 *
 * Pure: no side effects, no I/O — takes the questions + the answers map and
 * returns the payload array. A question with no (or mismatched) answer
 * degrades to that type's empty shape, so a partial submission never throws.
 */
export function buildAnswerPayloads(
  questions: QuestionTake[],
  answers: Record<string, QuestionAnswer>,
): QuizAnswerPayload[] {
  return questions.map((q) => ({
    questionId: q.id,
    answer: serializeAnswer(q, answers[q.id]),
  }));
}

function serializeAnswer(q: QuestionTake, answer: QuestionAnswer | undefined): string {
  switch (q.type) {
    case 'CHOICE':
      return JSON.stringify(answer?.type === 'CHOICE' ? answer.choices : []);
    case 'ORDER':
      return JSON.stringify(answer?.type === 'ORDER' ? answer.order : []);
    case 'MATCH': {
      const matches = answer?.type === 'MATCH' ? answer.matches : {};
      return JSON.stringify(Object.entries(matches).map(([left, right]) => [left, right]));
    }
    case 'SORT': {
      const placements = answer?.type === 'SORT' ? answer.placements : {};
      return JSON.stringify(Object.entries(placements).map(([card, area]) => [card, area]));
    }
    default:
      // TEXT
      return (answer?.type === 'TEXT' ? answer.text : '').trim();
  }
}

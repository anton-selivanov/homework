// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
//
// Quizzes (question banks) + the quiz-on-errand summary. A quiz is a
// sub-mode of an errand: a QUIZ-kind `Errand.quiz` references a quiz, and a
// quiz's `questions` are what get submitted.

/** The kind of answer a question expects (mirrors the backend `QuizQuestionType`). */
export type QuizQuestionType = 'TEXT' | 'CHOICE' | 'ORDER' | 'MATCH' | 'SORT';

/** How a question's matched items combine into a 0–1 score (mirrors `ScorerStrategy`). */
export type ScorerStrategy = 'PARTIAL_CREDIT' | 'BEST_PICK' | 'ALL_OR_NOTHING';

/** One scored item: an answer choice (CHOICE), a keyword (TEXT), or an item of the
 *  correct sequence (ORDER — where the array order itself is the answer key and the
 *  weight is ignored). */
export interface QuestionOption {
  text: string;
  score: number;
}

/** One side-pair for a MATCH question (an item to connect from one set to its partner in
 *  the other set) or a SORT question (the `left` card and its correct `right` area —
 *  several cards may share the same area). */
export interface MatchPair {
  left: string;
  right: string;
}

/** A quiz: a reusable bank of questions that QUIZ errands link to. */
export interface Quiz {
  id: string;
  title: string;
  /** Always set — the subject is required (DB `NOT NULL`; backend `@NotNull` on create). */
  subjectId: string;
  subjectName: string;
  /** Number of questions currently in the quiz. */
  questionCount: number;
}

/** A question belonging to a quiz. `options` are its scored items (CHOICE choices / TEXT keywords). */
export interface Question {
  id: string;
  quizId: string;
  prompt: string;
  type: QuizQuestionType;
  /** The scored items — CHOICE answer choices or TEXT keywords — each with a 0–1 weight. */
  options?: QuestionOption[];
  /** MATCH: the correct pairs (the answer key). SORT: the card→area pairs (the answer key). */
  matchPairs?: MatchPair[];
  /** How the matched items' weights combine into the question score. */
  scorerStrategy: ScorerStrategy;
}

/**
 * Payload for POST /quiz.
 *
 * The backend requires a subject (`@NotNull` on `subjectId`) — quizzes are scoped
 * by subject for counters, filtering and access control — so `subjectId` is
 * required here, not optional.
 */
export interface QuizCreatePayload {
  title: string;
  subjectId: string;
}

/** Payload for PUT /quiz/:id (partial update; omitted fields are unchanged). */
export interface QuizUpdatePayload {
  title?: string;
  subjectId?: string;
}

/** Payload for POST /quiz/:quizId/questions. */
export interface QuestionCreatePayload {
  prompt: string;
  type: QuizQuestionType;
  /** The scored items (CHOICE: the answer choices; TEXT: the keywords). */
  options: QuestionOption[];
  /** MATCH: the correct pairs to connect. */
  matchPairs?: MatchPair[];
  /** How the matched items' weights combine (default PARTIAL_CREDIT). */
  scorerStrategy: ScorerStrategy;
}

/** Payload for PUT /quiz/question/:questionId (partial update; omitted fields are unchanged). */
export interface QuestionUpdatePayload {
  prompt?: string;
  type?: QuizQuestionType;
  options?: QuestionOption[];
  matchPairs?: MatchPair[];
  scorerStrategy?: ScorerStrategy;
}

/** One quiz attempt's result (mirrors the backend response). */
export interface ErrandQuizSubmission {
  id: string;
  submittedAt: string;
  totalCount: number;
  /** Overall score, 0.0–1.0. */
  score: number;
}

/**
 * A sanitized question to be taken (no answer key): for CHOICE the option
 * labels only (no scores); for ORDER the item labels in a SHUFFLED order (the
 * stored order is the answer and is never sent); for MATCH the two sets (first
 * half left, second half right), each shuffled; for SORT the SHUFFLED cards in
 * `options` and the SHUFFLED distinct areas in `bins` (the pairing is the
 * answer and is never sent); for TEXT nothing (the keywords ARE the answer and
 * are withheld).
 */
export interface QuestionTake {
  id: string;
  prompt: string;
  type: QuizQuestionType;
  /** CHOICE: the option labels. ORDER: the item labels (shuffled). MATCH: the two
   *  shuffled sets. SORT: the shuffled card labels. TEXT: empty. */
  options: string[];
  /** SORT only: the (deduplicated, shuffled) area labels. Empty for other types. */
  bins?: string[];
}

/**
 * The student's in-progress answer to ONE question — a discriminated union
 * tagged with the question's type, so each member carries exactly its own
 * payload. `useTakeQuiz` keeps one of these per question id (a single
 * `Record<string, QuestionAnswer>` instead of five parallel per-type maps);
 * `utils/quiz/` serializes it into the wire shape on submit.
 */
/** CHOICE: the selected option texts. */
export interface ChoiceAnswer {
  type: 'CHOICE';
  choices: string[];
}
/** TEXT: the free text (trimmed on submit). */
export interface TextAnswer {
  type: 'TEXT';
  text: string;
}
/** ORDER: the item texts in the student's chosen order. */
export interface OrderAnswer {
  type: 'ORDER';
  order: string[];
}
/** MATCH: the left text → the right text it is paired with. */
export interface MatchAnswer {
  type: 'MATCH';
  matches: Record<string, string>;
}
/** SORT: the card text → the area it is placed in. */
export interface SortAnswer {
  type: 'SORT';
  placements: Record<string, string>;
}

export type QuestionAnswer = ChoiceAnswer | TextAnswer | OrderAnswer | MatchAnswer | SortAnswer;

/** One answer submitted for a quiz. CHOICE: JSON array of option texts; ORDER: JSON
 *  array of the item texts in the student's chosen order; TEXT: free text. */
export interface QuizAnswerPayload {
  questionId: string;
  answer: string;
}

/**
 * The QUIZ summary carried on an errand (`ErrandResponse.quiz`). Present only
 * for QUIZ errands that have a quiz linked; `null` otherwise.
 */
export interface ErrandQuiz {
  quizId: string;
  quizTitle?: string;
  questionCount?: number;
  shuffle?: boolean;
  submissionCount?: number;
  lastSubmission?: ErrandQuizSubmission | null;
}

/** Payload for PUT /errand/:id/quiz (link a quiz to a QUIZ errand). */
export interface QuizLinkPayload {
  quizId: string;
  /** Optional: shuffle the quiz's questions. */
  shuffle?: boolean;
}

// Search domain types. Re-exported via the types barrel (types/index.ts).
// Import search types from the ../types barrel, not from this file directly.
import type { Errand } from './errand';
import type { Occasion } from './occasion';
import type { Post } from './post';
import type { PagedSection } from './paging';

/** The ten domains a unified search spans (the staff-only ones come back
 * empty for READER callers). */
export type SearchType =
  | 'post'
  | 'errand'
  | 'occasion'
  | 'quiz'
  | 'question'
  | 'task'
  | 'answer'
  | 'proof'
  | 'assignment'
  | 'record';

/** A quiz bank that matched a search. */
export interface SearchQuiz {
  id: string;
  title: string;
  subjectId?: string;
  subjectName?: string;
  questionCount?: number;
}

/** A quiz question that matched a search (prompt + option texts). */
export interface SearchQuestion {
  id: string;
  quizId?: string;
  prompt?: string;
  options?: { text?: string }[];
  matchPairs?: { left?: string; right?: string }[];
}

/** A SIMPLE errand checklist item that matched a search. */
export interface SearchTask {
  id: string;
  errandId?: string;
  text?: string;
}

/** A submitted quiz answer that matched a search. */
export interface SearchAnswer {
  id: string;
  name?: string;
  value?: string;
  questionId?: string;
  quizId?: string;
}

/** A habit proof that matched a search. */
export interface SearchProof {
  id: string;
  name?: string;
  note?: string;
  evidencePostId?: string;
}

/** An assignment (work given to someone) that matched a search. */
export interface SearchAssignment {
  id: string;
  name?: string;
  kinds?: string[];
  assignee?: number;
  created?: string;
  updated?: string;
}

/** A recorded event (score, submit, tick, ...) that matched a search. */
export interface SearchRecord {
  id: string;
  event?: string;
  actor?: number;
  details?: unknown;
  occurred?: string;
}

/**
 * Response shape for GET /search?q=... — the matching items per domain, each
 * independently paged (a shared ?page=/ ?size= cursor; an exhausted domain
 * reports hasMore: false while the others keep going).
 */
export interface SearchResponse {
  posts: PagedSection<Post>;
  errands: PagedSection<Errand>;
  occasions: PagedSection<Occasion>;
  quizzes: PagedSection<SearchQuiz>;
  questions: PagedSection<SearchQuestion>;
  tasks: PagedSection<SearchTask>;
  answers: PagedSection<SearchAnswer>;
  proofs: PagedSection<SearchProof>;
  assignments: PagedSection<SearchAssignment>;
  records: PagedSection<SearchRecord>;
}

/** A unified, display-ready search result (one card). */
export interface SearchHit {
  type: SearchType;
  id: string;
  title: string;
  /** A short plain-text excerpt of the matched body (markdown stripped). */
  excerpt: string;
  /** A short human meta line (subject, date, location, etc). */
  meta: string;
  /** ISO-8601 instant used for newest-first ordering. */
  recency: string;
  /** Route the card links to (absent for hit kinds with no detail page). */
  link?: string;
  /** The subject this item belongs to, when it has one. */
  subjectId?: string;
  /** The display name of the subject, when the response carries one. */
  subjectName?: string;
  /** True for auto-generated errand report posts (posts only), shown as a report tag. */
  isErrandReport?: boolean;
  /** True when the post is a comment (posts only), shown with a 💬 icon. */
  isComment?: boolean;
}

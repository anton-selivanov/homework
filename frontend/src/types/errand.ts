// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
import type { ErrandQuiz } from './quiz';

export type ErrandKind = 'SIMPLE' | 'QUIZ' | 'HABIT';

/** The selectable errand kinds (value + display label) — the single source of truth. */
export const ERRAND_KINDS: { value: ErrandKind; label: string }[] = [
  { value: 'SIMPLE', label: 'Checklist (SIMPLE)' },
  { value: 'QUIZ', label: 'Quiz (QUIZ)' },
  { value: 'HABIT', label: 'Habit (HABIT)' },
];

export interface ErrandTask {
  id: string;
  orderNumber?: number;
  text: string;
  done: boolean;
  weight?: number;
  proofId?: string;
}

export interface ErrandHabit {
  currentStreak?: number;
  longestStreak?: number;
  lastCompletedAt?: string;
  doneToday?: boolean;
  proofPostId?: string;
}

export interface Errand {
  id: string;
  title: string;
  description: string;
  kind: ErrandKind;
  ownerId?: number;
  ownerName?: string;
  assigneeId?: number;
  assigneeName?: string;
  subjectId?: string;
  subjectName?: string;
  dueAt?: string;
  isRecurring: boolean;
  recurrenceRule?: string;
  createdAt: string;
  updatedAt: string;
  /** When the errand's current instance was archived (owner/ADMIN); absent/null = active.
   *  Non-recurring errands are hidden from the default list while archived; recurring
   *  errands stay visible with their due date advanced to the next occurrence. */
  archivedAt?: string;
  /** The newest auto-report post id for this errand (any kind), or null when none. */
  reportPostId?: string;
  progress?: number;
  tasks: ErrandTask[];
  /** QUIZ only: the linked quiz + submission summary (null for other kinds). */
  quiz?: ErrandQuiz;
  /** HABIT only: the running streak state (null for other kinds). */
  habit?: ErrandHabit;
}

/** Payload for POST /errand (create). */
export interface ErrandCreatePayload {
  title: string;
  description: string;
  kind: ErrandKind;
  isRecurring: boolean;
  /**
   * Required when {@link isRecurring} is true: a 6-field cron expression
   * (sec min hour day month weekday), e.g. `"0 0 8 * * *"` (08:00 daily).
   * Ignored when the errand is not recurring.
   */
  recurrenceRule?: string;
  /** Optional: the due date/time (ISO-8601 API datetime). */
  dueAt?: string;
  /** Optional: who does the work (a staff user). Defaults to the creator when omitted. */
  assigneeId?: number;
  /** Optional: the subject this errand relates to (a study subject). Omitted = no subject. */
  subjectId?: string;
}

/** Payload for PUT /errand/:id (partial update; omitted fields are unchanged). */
export interface ErrandUpdatePayload {
  title: string;
  description: string;
  /** Optional: reassign the errand to a different staff user (omitted = unchanged). */
  assigneeId?: number;
  /** Optional: change the errand's kind (SIMPLE/QUIZ/HABIT); omitted = unchanged. */
  kind?: ErrandKind;
  /** Optional: change the due date/time (ISO-8601 API datetime); omitted = unchanged. */
  dueAt?: string;
  /** Optional: change the subject (a study subject); omitted = unchanged. */
  subjectId?: string;
  /**
   * Optional: toggle recurrence. When false the server clears the rule; when
   * true a valid {@link recurrenceRule} is required.
   */
  isRecurring?: boolean;
  /**
   * Optional: the 6-field cron rule (sec min hour day month weekday). Required
   * when enabling recurrence; omitted = unchanged.
   */
  recurrenceRule?: string;
}

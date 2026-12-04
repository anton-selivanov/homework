// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
export interface Occasion {
  id: string;
  title: string;
  description: string;
  location: string;
  startAt: string; // ISO-8601 datetime string (e.g., "2026-07-12T09:00:00")
  endAt: string; // ISO-8601 datetime string (e.g., "2026-07-14T18:00:00")
  color?: string;
  subjectId?: string;
  createdAt: string;
  updatedAt: string;
}

/**
 * Payload for creating/updating an occasion. `title` is required; the rest
 * are optional so partial updates can be expressed explicitly.
 */
export interface OccasionInput {
  title: string;
  description?: string;
  location?: string;
  startAt?: string;
  endAt?: string;
  color?: string;
  subjectId?: string;
}

export interface TimeEvent {
  id: string;
  occasionId: string;
  /**
   * Set when this event is an errand (due date) rather than an occasion —
   * clicking it navigates to `/errands/{errandId}`. Mutually exclusive with
   * a real `occasionId` (which is empty for errand events).
   */
  errandId?: string;
  title: string;
  description: string;
  date: string; // YYYY-MM-DD

  /**
   * Grid-clamped times (6:00–19:00). These are used for positioning event
   * blocks within the 14-hour grid. For multi-day occasions the first day
   * is clamped at the start and the last day at the end.
   */
  startHour: number;
  startMinute: number;
  endHour: number;
  endMinute: number;

  location?: string;
  color?: string;

  /**
   * Unclamped (real) times, used for the display label so users see the
   * actual event start/end even when clamped by the grid range.
   * Only set when the clamped and real values differ.
   */
  realStartHour?: number;
  realStartMinute?: number;
  realEndHour?: number;
  realEndMinute?: number;
}

/** The three views shown on the Schedule page (see `components/schedule/`). */
export type ScheduleView = 'week' | 'month' | 'year';

/**
 * Pure data transformation: expand an errand the current user is involved in
 * (owner or assignee) into a `TimeEvent` pinned to its due date, so the
 * weekly schedule shows "my errands" — both the work assigned to me and the
 * ones I own (to check progress and plan correction work).
 *
 * The grid renders 06:00–19:00; a due date is date-only, so the block sits at
 * the top of the day (06:00–07:00) in a distinct errand color, titled
 * "⚑ Errand: …". Returns `null` for errands without a due date — they have
 * nothing to anchor to a day.
 */
import type { Errand, TimeEvent, User } from '../../types';
import { GRID_START_HOUR } from './scheduleLayout';
import { toLocalDateComponents } from '../timezone';

/** Distinct from the default occasion blue so errands read at a glance. */
export const ERRAND_EVENT_COLOR = '#f59e0b';
/** Errand blocks occupy the top slot of the day (date-only due dates). */
const ERRAND_EVENT_END_HOUR = GRID_START_HOUR + 1;

/** True when the user should see the errand in the calendar: owner or assignee. */
export function isMyErrand(errand: Errand, user: User | null): boolean {
  if (!user) return false;
  return (
    (errand.ownerId != null && errand.ownerId === user.id) ||
    (errand.assigneeId != null && errand.assigneeId === user.id)
  );
}

/** Map an errand with a due date to a top-of-day `TimeEvent`, or `null`. */
export function errandToTimeEvent(errand: Errand): TimeEvent | null {
  if (!errand.dueAt) return null;
  const due = new Date(errand.dueAt);
  if (isNaN(due.getTime())) return null;
  return {
    id: `errand-${errand.id}`,
    occasionId: '',
    errandId: errand.id,
    title: `⚑ Errand: ${errand.title}`,
    description: errand.description,
    date: toLocalDateComponents(errand.dueAt).date,
    startHour: GRID_START_HOUR,
    startMinute: 0,
    endHour: ERRAND_EVENT_END_HOUR,
    endMinute: 0,
    color: ERRAND_EVENT_COLOR,
  };
}

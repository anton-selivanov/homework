/**
 * Pure data transformation: expand a single `Occasion` into one `TimeEvent`
 * per day it spans.
 *
 * The grid only renders 06:00–19:00, so for multi-day occasions the first and
 * last day must be clamped while middle days occupy the full window:
 *
 *   - Day 1 (== start date): start = max(realStart, 06:00), end = 19:59
 *   - Middle days:            start = 06:00,                  end = 19:59
 *   - Last day (== end date):  start = 06:00,                  end = min(realEnd, 19:59)
 *   - Single-day occasion:     start = max(realStart, 06:00),  end = min(realEnd, 19:59)
 *
 * The `real*` fields on the returned events preserve the unclamped times so
 * the display label can show the true start/end (see `TimeEvent` in types.ts).
 *
 * Returns `[]` when the occasion has no usable start/end datetimes.
 */
import type { Occasion, TimeEvent } from '../../types';
import {
  GRID_START_HOUR,
  GRID_END_HOUR,
  GRID_END_MINUTE,
  DEFAULT_OCCASION_COLOR,
} from './scheduleLayout';

export function occasionToTimeEvents(occasion: Occasion): TimeEvent[] {
  if (!occasion.startAt || !occasion.endAt) {
    return [];
  }

  const start = new Date(occasion.startAt);
  const end = new Date(occasion.endAt);
  const color = occasion.color || DEFAULT_OCCASION_COLOR;
  const description = occasion.description || '';
  const location = occasion.location || '';

  // Generate one TimeEvent for each day the occasion spans
  const events: TimeEvent[] = [];
  const currentDay = new Date(start);
  // Reset to start of day for date comparison
  currentDay.setHours(0, 0, 0, 0);
  const endDay = new Date(end);
  endDay.setHours(0, 0, 0, 0);

  const startDay = new Date(start);
  startDay.setHours(0, 0, 0, 0);
  const endDayDate = new Date(end);
  endDayDate.setHours(0, 0, 0, 0);

  // Extract the real start/end time components once from the original occasion times
  const realStartHour = start.getHours();
  const realStartMinute = start.getMinutes();
  const realEndHour = end.getHours();
  const realEndMinute = end.getMinutes();

  let eventIdCounter = 0;
  while (currentDay <= endDay) {
    // Build the calendar-day string from LOCAL components. Using toISOString()
    // would serialize to UTC and can shift the day by an hour for non-UTC
    // timezones (e.g. a local morning maps to the previous UTC day).
    const yyyy = currentDay.getFullYear();
    const mm = String(currentDay.getMonth() + 1).padStart(2, '0');
    const dd = String(currentDay.getDate()).padStart(2, '0');
    const dateStr = `${yyyy}-${mm}-${dd}`;

    // For the first day, clamp start time to grid range (6 AM - 9 PM); for subsequent days, use 6:00 AM
    const isFirstDay = currentDay.getTime() === startDay.getTime();
    const dayStartHour = isFirstDay ? Math.max(realStartHour, GRID_START_HOUR) : GRID_START_HOUR;
    const dayStartMinute = isFirstDay ? realStartMinute : 0;

    // For the last day, clamp end time to grid range (6 AM - 9 PM); for other days, use 7:59 PM
    const isLastDay = currentDay.getTime() === endDayDate.getTime();
    const dayEndHour = isLastDay ? Math.min(realEndHour, GRID_END_HOUR) : GRID_END_HOUR;
    const dayEndMinute = isLastDay ? realEndMinute : GRID_END_MINUTE;

    // Store real times for display in labels (only on first/last day where they matter)
    const displayStartHour = isFirstDay ? realStartHour : dayStartHour;
    const displayStartMinute = isFirstDay ? realStartMinute : dayStartMinute;
    const displayEndHour = isLastDay ? realEndHour : dayEndHour;
    const displayEndMinute = isLastDay ? realEndMinute : dayEndMinute;

    events.push({
      id: `${occasion.id}-${eventIdCounter}`,
      occasionId: occasion.id,
      title: occasion.title,
      description,
      date: dateStr,
      startHour: dayStartHour,
      startMinute: dayStartMinute,
      endHour: dayEndHour,
      endMinute: dayEndMinute,
      location,
      color,
      // Real (unclamped) time for display in labels
      realStartHour: displayStartHour,
      realStartMinute: displayStartMinute,
      realEndHour: displayEndHour,
      realEndMinute: displayEndMinute,
    });

    // Move to next day
    currentDay.setDate(currentDay.getDate() + 1);
    eventIdCounter++;
  }

  return events;
}

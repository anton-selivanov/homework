/**
 * Pure helpers for the weekly schedule grid.
 *
 * These functions are side-effect free and unit-testable. They are used by
 * `WeeklyGrid` for date computation, event overlap detection, column layout
 * assignment, and pixel-position calculation.
 */

import type { CSSProperties } from 'react';
import type { TimeEvent } from '../../types';
import { localDateStr } from '../timezone';

/**
 * Visible grid window: the grid displays 06:00–20:00 (14 one-hour slots, 6..19).
 * These are the single source of truth for the window's bounds — imported by
 * `occasionMapping` (event clamping) and `WeeklyGrid` (positioning) so the
 * window can't drift between them.
 */
export const GRID_START_HOUR = 6; // first displayed hour (06:00)
export const GRID_END_HOUR = 19; // last displayed hour slot (19:00–20:00)
export const GRID_END_MINUTE = 59; // end-of-window minute for full-window days

export const HOURS = Array.from(
  { length: GRID_END_HOUR - GRID_START_HOUR + 1 },
  (_, i) => i + GRID_START_HOUR,
); // 6:00 AM to 7:00 PM
export const GRID_HEIGHT = 840; // px total for the 14-hour grid
export const HOUR_PX = GRID_HEIGHT / HOURS.length; // 60px per hour

/** Default accent for a new/unsaved event — the single source of truth. */
export const DEFAULT_OCCASION_COLOR = '#3b82f6';

/** Short weekday names (Sun–Sat) for the grid header / day chips. */
export const DAY_NAMES = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

/**
 * Build an unsaved, in-place draft `TimeEvent` for when the user clicks an
 * empty slot on the grid. The draft is intentionally blank (no title, no
 * occasion) — the parent fills it in after the user confirms. Kept pure so the
 * grid handler stays event-wiring and the shape is unit-testable.
 */
export function createDraftEvent(date: string, startHour: number): TimeEvent {
  return {
    id: Math.random().toString(36).slice(2, 11),
    occasionId: '',
    date,
    title: '',
    description: '',
    location: '',
    startHour,
    startMinute: 0,
    endHour: startHour + 1,
    endMinute: 0,
    color: DEFAULT_OCCASION_COLOR,
  };
}

/** Return an array of 7 Date objects (Sun–Sat) for the week containing `refDate`. */
export function getWeekDates(refDate: Date): Date[] {
  const start = new Date(refDate);
  start.setDate(start.getDate() - start.getDay());
  start.setHours(0, 0, 0, 0);

  return Array.from({ length: 7 }, (_, i) => {
    const d = new Date(start);
    d.setDate(d.getDate() + i);
    return d;
  });
}

/** Format a 7-day array as a human-readable range, e.g. "Jul 14 - 20, 2026". */
export function formatDateRange(dates: Date[]): string {
  const fmt = (d: Date) => d.toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
  const start = dates[0];
  const end = dates[6];

  if (start.getMonth() === end.getMonth()) {
    return `${fmt(start)} - ${end.getDate()}, ${start.getFullYear()}`;
  }
  return `${fmt(start)} - ${fmt(end)}, ${end.getFullYear()}`;
}

/** Return true if two events overlap in time. */
export function eventsOverlap(a: TimeEvent, b: TimeEvent): boolean {
  const aStart = a.startHour + a.startMinute / 60;
  const aEnd = a.endHour + a.endMinute / 60;
  const bStart = b.startHour + b.startMinute / 60;
  const bEnd = b.endHour + b.endMinute / 60;
  return aStart < bEnd && bStart < aEnd;
}

/** Column assignment for a set of events (greedy coloring). */
export interface EventColumn {
  col: number;
  totalCols: number;
}

/**
 * Assign each event to a column index so that overlapping events get
 * distinct columns. Returns a map of event.id → { col, totalCols }.
 */
export function getEventLayout(events: TimeEvent[]): Map<string, EventColumn> {
  if (events.length === 0) return new Map();

  const layout = new Map<string, EventColumn>();
  const columns: TimeEvent[][] = [];

  for (const event of events) {
    let placed = false;
    for (let ci = 0; ci < columns.length; ci++) {
      const col = columns[ci];
      if (col.every((e) => !eventsOverlap(event, e))) {
        col.push(event);
        layout.set(event.id, { col: ci, totalCols: columns.length });
        placed = true;
        break;
      }
    }
    if (!placed) {
      const newCol = [event];
      columns.push(newCol);
      layout.set(event.id, { col: columns.length - 1, totalCols: columns.length });
    }
  }

  return layout;
}

/**
 * Compute CSS positioning for an event block within the grid.
 *
 * @param event       - the event to position
 * @param layoutInfo  - column info from `getEventLayout` (optional; if absent, full-width)
 */
export function getEventStyle(event: TimeEvent, layoutInfo?: EventColumn): CSSProperties {
  const startHour = event.startHour + event.startMinute / 60;
  const endHour = event.endHour + event.endMinute / 60;
  const top = (startHour - 6) * HOUR_PX;
  const height = (endHour - startHour) * HOUR_PX;

  if (layoutInfo) {
    const { col, totalCols } = layoutInfo;
    const gap = 0.5;
    const effectiveGap = gap * 2;
    const colWidth = (100 - effectiveGap * (totalCols - 1)) / totalCols;
    const left = col * (colWidth + gap);

    return {
      top: `${top}px`,
      height: `${Math.max(height - 2, 20)}px`,
      left: `${left}%`,
      width: `${colWidth}%`,
    };
  }

  return {
    top: `${top}px`,
    height: `${Math.max(height - 2, 20)}px`,
    left: '4px',
    right: '4px',
    width: 'auto',
  };
}

/**
 * Position of "now" as a px offset from the top of the grid body, clamped to
 * ≥ 0. Single source of truth for this mapping so `WeeklyGrid` doesn't
 * re-derive it in several places.
 */
export function nowToGridPx(now: Date): number {
  const hoursFloat = now.getHours() + now.getMinutes() / 60;
  return Math.max(0, (hoursFloat - GRID_START_HOUR) * HOUR_PX);
}

/** Convert a click Y position (px from top of grid body) to a 24-hour clock hour. */
export function clickYToHour(y: number): number {
  return Math.floor(y / HOUR_PX) + GRID_START_HOUR;
}

/**
 * Resolve the hour the user clicked on a day column, or `null` when the click
 * should be ignored (it landed on an event block, or is outside the 6:00–19:00
 * grid window).
 *
 * Kept here (not in the component) so the "is this a valid empty slot" rule is
 * a single, reviewable source of truth. The event-block guard is expressed via
 * a CSS selector passed in, so this module stays React/CSS-free.
 *
 * @param e             - the click event
 * @param dayColumn     - the day-column element that was clicked
 * @param eventSelector - selector that matches event blocks (e.g. `.${styles.event}`)
 */
export interface ClickEventLike {
  clientY: number;
  target: EventTarget | null;
}

export function resolveClickedHour(
  e: ClickEventLike,
  dayColumn: HTMLElement,
  eventSelector: string,
): number | null {
  if (e.target instanceof Element && e.target.closest(eventSelector)) return null;
  const rect = dayColumn.getBoundingClientRect();
  const y = e.clientY - rect.top + dayColumn.scrollTop;
  const hour = clickYToHour(y);
  if (hour < GRID_START_HOUR || hour > GRID_END_HOUR) return null;
  return hour;
}

/**
 * Format an event's displayed time as `HH:MM - HH:MM`, preferring the
 * "real" (raw backend) start/end when present, falling back to the grid
 * start/end. Zero-padded.
 */
export function formatEventTime(event: TimeEvent): string {
  const part = (h: number, m: number) =>
    `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
  const start = part(
    event.realStartHour ?? event.startHour,
    event.realStartMinute ?? event.startMinute,
  );
  const end = part(event.realEndHour ?? event.endHour, event.realEndMinute ?? event.endMinute);
  return `${start} - ${end}`;
}

/**
 * Shift a week-start string by ±1 week. Returns the new `YYYY-MM-DD` string.
 * (The local date helpers `localDateStr` and `getWeekStartStr` live in
 * `utils/timezone.ts`, the single source of truth for local date strings.)
 */
export function shiftWeek(weekStartStr: string, weeks: number): string {
  const d = new Date(weekStartStr + 'T00:00:00');
  d.setDate(d.getDate() + weeks * 7);
  return localDateStr(d);
}

/**
 * Shift a date string by ±N days. Returns the new `YYYY-MM-DD` string.
 */
export function shiftDay(dateStr: string, days: number): string {
  const d = new Date(dateStr + 'T00:00:00');
  d.setDate(d.getDate() + days);
  return localDateStr(d);
}

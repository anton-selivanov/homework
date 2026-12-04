/**
 * Pure date helpers for the month / year schedule views.
 *
 * Side-effect free and unit-testable (see `monthYear.test.ts`). Complements
 * `utils/schedule/.ts` (week-level math) with month/year-level math so the
 * month / year grids stay React-free. All local dates are built from local
 * components — never `Date.toISOString()` (the app-wide rule in
 * `utils/timezone`).
 */
import type { Occasion, TimeEvent } from '../../types';

/** Full month names (0-based index matches `Date.getMonth()`). */
export const MONTH_NAMES = [
  'January',
  'February',
  'March',
  'April',
  'May',
  'June',
  'July',
  'August',
  'September',
  'October',
  'November',
  'December',
];

/** A calendar month as `{ year, month }` (month is 0-based, like `Date.getMonth()`). */
export interface YearMonth {
  year: number;
  month: number;
}

/**
 * The 42 (6×7) Sunday-aligned dates covering `year`/`month`. Includes the
 * trailing days of the previous month and leading days of the next month so the
 * grid always renders six full weeks (matching the week grid's Sun–Sat columns).
 */
export function getMonthGridDates(year: number, month: number): Date[] {
  const firstOfMonth = new Date(year, month, 1);
  const startOffset = firstOfMonth.getDay(); // 0 = Sunday … 6 = Saturday
  const gridStart = new Date(year, month, 1 - startOffset);
  return Array.from({ length: 42 }, (_, i) => {
    const d = new Date(gridStart);
    d.setDate(d.getDate() + i);
    return d;
  });
}

/** "July 2026" — the month-view nav label. */
export function getMonthLabel(year: number, month: number): string {
  return `${MONTH_NAMES[month]} ${year}`;
}

/**
 * Shift a month by `delta` months (negative is fine), carrying into the
 * previous/next year as needed. Returns a new `{ year, month }` (never mutates).
 */
export function shiftMonth(year: number, month: number, delta: number): YearMonth {
  const total = year * 12 + month + delta;
  return {
    year: Math.floor(total / 12),
    month: ((total % 12) + 12) % 12,
  };
}

/** Shift a year by `delta` (negative is fine). */
export function shiftYear(year: number, delta: number): number {
  return year + delta;
}

/**
 * Group per-day `TimeEvent`s by their local date (`YYYY-MM-DD`). The month view
 * reads this to render each day's occasion chips. (Week-level grouping lives in
 * `hooks/useWeekGrid`; this is the window-agnostic variant.)
 */
export function eventsByDate(events: TimeEvent[]): Record<string, TimeEvent[]> {
  const map: Record<string, TimeEvent[]> = {};
  for (const e of events) {
    (map[e.date] ??= []).push(e);
  }
  return map;
}

/**
 * Per-month occasion counts for a given year (index = 0-based month). Each
 * occasion is counted once for every month its window overlaps — so a
 * June→July trip counts toward both. Drives the year view's month tiles.
 * (Counts occasions, not errands — the year view is a calendar at a glance.)
 */
export function occasionsByMonth(occasions: Occasion[], year: number): number[] {
  const counts = new Array<number>(12).fill(0);
  for (const o of occasions) {
    if (!o.startAt || !o.endAt) continue;
    const start = new Date(o.startAt);
    const end = new Date(o.endAt);
    if (isNaN(start.getTime()) || isNaN(end.getTime())) continue;
    if (start.getTime() > end.getTime()) continue;

    const seen = new Set<number>();
    let cur = new Date(start.getFullYear(), start.getMonth(), 1);
    const last = new Date(end.getFullYear(), end.getMonth(), 1);
    let guard = 0; // safety cap (50 yrs) so a malformed span can't loop forever
    while (cur.getTime() <= last.getTime() && guard < 600) {
      const y = cur.getFullYear();
      const m = cur.getMonth();
      if (y === year && !seen.has(m)) {
        seen.add(m);
        counts[m] += 1;
      }
      cur = new Date(y, m + 1, 1);
      guard += 1;
    }
  }
  return counts;
}

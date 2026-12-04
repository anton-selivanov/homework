/**
 * Month view of the schedule: a standard calendar grid (up to 6×7, Sunday-first)
 * with one colored chip per occasion/errand falling on each day.
 *
 * Presentational + interaction wiring only; the pure month math lives in
 * `utils/schedule/.ts`. Interactions:
 *   - click a day cell (empty area)  → `onDayClick(dateStr)` — the page drills
 *     into the Week view for that date (the existing editing surface).
 *   - click an occasion chip          → `onEventClick(event)` — the page routes
 *     to the occasion detail / errand page (reusing the week-view handlers).
 * Editing itself is unchanged: it happens in the week grid + occasion pages.
 */
import { useMemo, type ReactNode } from 'react';
import type { TimeEvent } from '../../types';
import { getMonthGridDates, getMonthLabel, eventsByDate } from '../../utils/schedule/monthYear';
import {
  DAY_NAMES,
  DEFAULT_OCCASION_COLOR,
  formatEventTime,
} from '../../utils/schedule/scheduleLayout';
import { localDateStr } from '../../utils/timezone';
import WeekNavBar from './WeekNavBar';
import styles from './MonthlyGrid.module.css';

export interface MonthlyGridProps {
  events: TimeEvent[];
  /** Year + 0-based month to display. Owned by the parent. */
  year: number;
  month: number;
  onPrevMonth: () => void;
  onNextMonth: () => void;
  onToday: () => void;
  /** Provided only for editors (the page omits it when read-only). */
  onAddOccasion?: () => void;
  /** Drill down into the Week view for the clicked date. */
  onDayClick: (dateStr: string) => void;
  /** Open a specific occasion/errand (view/edit via the detail page). */
  onEventClick: (event: TimeEvent) => void;
  /** Optional view switcher rendered in the nav bar (before the prev/next buttons). */
  viewSwitcher?: ReactNode;
}

/** How many chips a day cell shows before collapsing the rest into "+N more". */
const MAX_CHIPS = 3;

export default function MonthlyGrid({
  events,
  year,
  month,
  onPrevMonth,
  onNextMonth,
  onToday,
  onAddOccasion,
  onDayClick,
  onEventClick,
  viewSwitcher,
}: MonthlyGridProps) {
  const gridDates = useMemo(() => getMonthGridDates(year, month), [year, month]);
  const byDate = useMemo(() => eventsByDate(events), [events]);
  // "Today" is computed at render time so the highlight stays correct if the
  // component is mounted across midnight (same reasoning as WeeklyGrid).
  const todayStr = localDateStr();

  return (
    <div className={styles.monthlyGridContainer}>
      <WeekNavBar
        title="Monthly Schedule"
        weekLabel={getMonthLabel(year, month)}
        onPrev={onPrevMonth}
        onNext={onNextMonth}
        onToday={onToday}
        onAddOccasion={onAddOccasion}
        navUnit="month"
        viewSwitcher={viewSwitcher}
      />

      <div className={styles.weekHeaderRow}>
        {DAY_NAMES.map((name) => (
          <div key={name} className={styles.weekHeaderCell}>
            {name}
          </div>
        ))}
      </div>

      <div className={styles.monthGrid}>
        {gridDates.map((date) => {
          const dateStr = localDateStr(date);
          const inMonth = date.getMonth() === month;
          const isToday = dateStr === todayStr;
          const dayEvents = byDate[dateStr] || [];
          const shown = dayEvents.slice(0, MAX_CHIPS);
          const extra = dayEvents.length - shown.length;

          return (
            <div
              key={dateStr}
              className={[
                styles.dayCell,
                !inMonth ? styles.outside : '',
                isToday ? styles.today : '',
              ]
                .filter(Boolean)
                .join(' ')}
              role="button"
              tabIndex={0}
              aria-label={`Open ${dateStr}`}
              onClick={() => onDayClick(dateStr)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' || e.key === ' ') {
                  e.preventDefault();
                  onDayClick(dateStr);
                }
              }}
            >
              <div className={styles.dayNumber}>{date.getDate()}</div>
              <div className={styles.chips}>
                {shown.map((event) => (
                  <button
                    key={event.id}
                    type="button"
                    className={styles.chip}
                    style={{ background: event.color || DEFAULT_OCCASION_COLOR }}
                    title={`${event.title} · ${formatEventTime(event)}`}
                    onClick={(e) => {
                      e.stopPropagation();
                      onEventClick(event);
                    }}
                  >
                    <span className={styles.chipTitle}>{event.title}</span>
                  </button>
                ))}
                {extra > 0 && <div className={styles.more}>+{extra} more</div>}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}

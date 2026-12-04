import { useEffect, useRef } from 'react';
import type { ReactNode } from 'react';
import type { TimeEvent } from '../../types';
import {
  shiftWeek,
  getEventLayout,
  createDraftEvent,
  nowToGridPx,
  GRID_HEIGHT,
  DAY_NAMES,
} from '../../utils/schedule/scheduleLayout';
import { getWeekStartStr, localDateStr } from '../../utils/timezone';
import WeekNavBar from './WeekNavBar';
import DayHeaderCell from './DayHeaderCell';
import DayChipRow from './DayChipRow';
import TimeColumn from './TimeColumn';
import DayColumn from './DayColumn';
import { useWeekGrid } from '../../hooks/occasions/useWeekGrid';
import { useScheduleGrid } from '../../hooks/core/useMediaQuery';
import { useMobileDayNav } from '../../hooks/occasions/useMobileDayNav';
import styles from './WeeklyGrid.module.css';

export interface WeeklyGridProps {
  events: TimeEvent[];
  /** Week-start date (Sun) as `YYYY-MM-DD`. Owned by the parent. */
  currentWeekStart: string;
  /** Called when the user navigates weeks (prev/next/today). */
  onWeekChange: (weekStart: string) => void;
  /**
   * Fired when the user clicks an empty slot (draft event for that slot):
   * the page opens the Add Occasion form pre-filled with the slot's date-time.
   */
  onAddEvent?: (event: TimeEvent) => void;
  onEditEventNavigate?: (event: TimeEvent) => void;
  onEventClick?: (event: TimeEvent) => void;
  onAddOccasion?: () => void;
  readOnly?: boolean;
  /** Optional view switcher rendered in the nav bar (before the prev/next buttons). */
  viewSwitcher?: ReactNode;
}

/**
 * Read-only weekly schedule grid.
 *
 * Week navigation is **controlled**: the parent owns `currentWeekStart` and
 * receives the new value via `onWeekChange`. All date, overlap, and pixel math
 * lives in `utils/schedule/.ts` (pure & unit-testable); this component
 * only handles rendering and wiring user interactions.
 */
export default function WeeklyGrid({
  events,
  currentWeekStart,
  onWeekChange,
  onAddEvent,
  onEditEventNavigate,
  onEventClick,
  onAddOccasion,
  readOnly = false,
  viewSwitcher,
}: WeeklyGridProps) {
  const { weekDates, weekDatesStr, eventsByDate, weekLabel } = useWeekGrid(
    events,
    currentWeekStart,
  );
  // Wide viewports (>= 769px) get the full 7-day grid; phones (<= 768px)
  // get the single-day view. Aligned with the AppShell mobile breakpoint.
  const isWide = useScheduleGrid();

  // Scroll container (shared by the mobile and desktop grid bodies).
  const bodyRef = useRef<HTMLDivElement>(null);

  // Computed at render time so the "today" highlight stays correct if the
  // component is mounted across midnight.
  const today = new Date();
  const todayStr = localDateStr(today);

  // Mobile single-day navigation (day selection + week-boundary crossing).
  const {
    selectedDayIndex,
    setSelectedDayIndex,
    handleMobilePrev,
    handleMobileNext,
    handleMobileToday,
    mobileDayLabel,
  } = useMobileDayNav({ currentWeekStart, weekDates, weekDatesStr, todayStr, onWeekChange });

  // On open / week change / (mobile) day change, bring the current time into
  // view instead of always starting at the top (6:00 AM). Only auto-scrolls
  // when "today" is the day/week actually being shown, so navigating to
  // another week or day doesn't yank the view around.
  useEffect(() => {
    const body = bodyRef.current;
    if (!body) return;
    const now = new Date();
    const nowStr = localDateStr(now);
    const todayInView = isWide
      ? weekDatesStr.includes(nowStr)
      : (weekDatesStr[selectedDayIndex] ?? '') === nowStr;
    if (!todayInView) return;
    const top = Math.max(0, nowToGridPx(now) - 80);
    body.scrollTo({ top, behavior: 'smooth' });
  }, [isWide, selectedDayIndex, weekDatesStr]);

  // Empty-slot click → open the Add Occasion form pre-filled for that slot.
  const handleDayColumnClick = (dateStr: string, hour: number) => {
    if (readOnly || !onAddEvent) return;
    onAddEvent(createDraftEvent(dateStr, hour));
  };

  const handleEventClick = (event: TimeEvent) => {
    if (onEventClick) {
      onEventClick(event);
    } else if (onEditEventNavigate) {
      onEditEventNavigate(event);
    }
  };

  const navCommon = {
    weekLabel,
    onPrev: () => onWeekChange(shiftWeek(currentWeekStart, -1)),
    onNext: () => onWeekChange(shiftWeek(currentWeekStart, 1)),
    onToday: () => onWeekChange(getWeekStartStr(today)),
    onAddOccasion,
  };

  if (!isWide) {
    const selectedDateStr = weekDatesStr[selectedDayIndex] ?? weekDatesStr[0];
    const selectedEvents = eventsByDate[selectedDateStr] || [];
    const selectedLayout = getEventLayout(selectedEvents);
    const currentTimePx = nowToGridPx(today);

    return (
      <div className={styles.weeklyGridContainer}>
        <WeekNavBar
          weekLabel={mobileDayLabel}
          onPrev={handleMobilePrev}
          onNext={handleMobileNext}
          onToday={handleMobileToday}
          onAddOccasion={onAddOccasion}
          navUnit="day"
          viewSwitcher={viewSwitcher}
        />
        <DayChipRow
          weekDates={weekDates}
          selectedDateStr={selectedDateStr}
          todayStr={todayStr}
          onSelect={(dateStr) => {
            const i = weekDatesStr.indexOf(dateStr);
            if (i >= 0) setSelectedDayIndex(i);
          }}
        />
        <div
          className={styles.weeklyGridBody}
          // Screen-aware canvas (A + B): the cap is GRID_HEIGHT — the same constant
          // that defines HOUR_PX, so the canvas can't drift from the px math — the
          // preferred value fills the viewport minus page chrome, and the 420px
          // floor keeps a usable canvas on short viewports.
          style={{ height: `clamp(420px, calc(100dvh - 200px), ${GRID_HEIGHT}px)` }}
          ref={bodyRef}
        >
          <TimeColumn />
          <DayColumn
            dateStr={selectedDateStr}
            isToday={selectedDateStr === todayStr}
            events={selectedEvents}
            layout={selectedLayout}
            readOnly={readOnly}
            currentTimePx={currentTimePx}
            onSlotClick={handleDayColumnClick}
            onEventClick={handleEventClick}
          />
        </div>
      </div>
    );
  }

  return (
    <div className={styles.weeklyGridContainer}>
      <WeekNavBar {...navCommon} viewSwitcher={viewSwitcher} />

      <div className={styles.weeklyGridTopHeader}>
        <div className={styles.weeklyGridCornerCell}>Time</div>
        {weekDates.map((date, i) => (
          <DayHeaderCell
            key={i}
            dayName={DAY_NAMES[i]}
            dayNumber={date.getDate()}
            isToday={localDateStr(date) === todayStr}
          />
        ))}
      </div>

      <div
        className={styles.weeklyGridBody}
        // Screen-aware canvas (A + B): see the mobile branch above.
        style={{ height: `clamp(420px, calc(100dvh - 200px), ${GRID_HEIGHT}px)` }}
        ref={bodyRef}
      >
        <TimeColumn />
        {weekDates.map((date, dayIndex) => {
          const dateStr = localDateStr(date);
          const dayEvents = eventsByDate[dateStr] || [];
          return (
            <DayColumn
              key={dayIndex}
              dateStr={dateStr}
              isToday={dateStr === todayStr}
              events={dayEvents}
              layout={getEventLayout(dayEvents)}
              readOnly={readOnly}
              currentTimePx={nowToGridPx(today)}
              onSlotClick={handleDayColumnClick}
              onEventClick={handleEventClick}
            />
          );
        })}
      </div>
    </div>
  );
}

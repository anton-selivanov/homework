import { useState, useRef, useCallback, useEffect } from 'react';
import { shiftWeek } from '../../utils/schedule/scheduleLayout';
import { getWeekStartStr } from '../../utils/timezone';

interface UseMobileDayNavParams {
  currentWeekStart: string;
  weekDates: Date[];
  weekDatesStr: string[];
  todayStr: string;
  onWeekChange: (weekStart: string) => void;
}

interface UseMobileDayNavReturn {
  selectedDayIndex: number;
  setSelectedDayIndex: (i: number) => void;
  handleMobilePrev: () => void;
  handleMobileNext: () => void;
  handleMobileToday: () => void;
  mobileDayLabel: string;
}

/**
 * Mobile single-day navigation for the WeeklyGrid.
 *
 * Arrows navigate by **day** (not week): prev/next step through the 7 days of
 * the current week, crossing into the adjacent week at the boundaries.
 * "Today" jumps to the current week and highlights today's day.
 *
 * When the displayed week changes externally, the selection resets to today
 * (if in this week) or day 0 — unless a boundary crossing intentionally set it.
 */
export function useMobileDayNav({
  currentWeekStart,
  weekDates,
  weekDatesStr,
  todayStr,
  onWeekChange,
}: UseMobileDayNavParams): UseMobileDayNavReturn {
  const [selectedDayIndex, setSelectedDayIndex] = useState(0);

  // Skip the next week-change effect when we intentionally set the day as part
  // of a boundary crossing (e.g., prev from Sunday → last day of prev week).
  const skipDayReset = useRef(false);

  // When the displayed week changes, reset the mobile selection to today (if
  // today is in this week) or the first day — the natural default.
  useEffect(() => {
    if (skipDayReset.current) {
      skipDayReset.current = false;
      return;
    }
    const idx = weekDatesStr.indexOf(todayStr);
    setSelectedDayIndex(idx >= 0 ? idx : 0);
  }, [weekDatesStr, todayStr]);

  const handleMobilePrev = useCallback(() => {
    if (selectedDayIndex > 0) {
      setSelectedDayIndex(selectedDayIndex - 1);
    } else {
      // Go to last day of previous week
      skipDayReset.current = true;
      onWeekChange(shiftWeek(currentWeekStart, -1));
      setSelectedDayIndex(6);
    }
  }, [selectedDayIndex, currentWeekStart, onWeekChange]);

  const handleMobileNext = useCallback(() => {
    if (selectedDayIndex < 6) {
      setSelectedDayIndex(selectedDayIndex + 1);
    } else {
      // Go to first day of next week
      skipDayReset.current = true;
      onWeekChange(shiftWeek(currentWeekStart, 1));
      setSelectedDayIndex(0);
    }
  }, [selectedDayIndex, currentWeekStart, onWeekChange]);

  const handleMobileToday = useCallback(() => {
    onWeekChange(getWeekStartStr(new Date(todayStr + 'T00:00:00')));
    const idx = weekDatesStr.indexOf(todayStr);
    setSelectedDayIndex(idx >= 0 ? idx : 0);
  }, [todayStr, weekDatesStr, onWeekChange]);

  // Format the currently-selected day as a readable label for mobile nav.
  const selectedDateObj = weekDates[selectedDayIndex] ?? weekDates[0];
  const mobileDayLabel = selectedDateObj.toLocaleDateString('en-US', {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
  });

  return {
    selectedDayIndex,
    setSelectedDayIndex,
    handleMobilePrev,
    handleMobileNext,
    handleMobileToday,
    mobileDayLabel,
  };
}

/**
 * Week / month / year view navigation state for the Schedule page.
 *
 * Extracted from `useSchedulePage` so the view-switching logic
 * (anchors, shift handlers, drill-down) is a self-contained hook
 * that can be tested in isolation.
 *
 * Each view keeps its own anchor so switching views stays predictable;
 * every "Today" re-centers that view. Anchors default to the current
 * period on load.
 */
import { useState, useMemo, useCallback } from 'react';
import { shiftMonth, shiftYear, occasionsByMonth } from '../../utils/schedule/monthYear';
import type { YearMonth } from '../../utils/schedule/monthYear';
import { getWeekStartStr } from '../../utils/timezone';
import type { Occasion, ScheduleView } from '../../types';

export interface UseScheduleViewOptions {
  /** All loaded occasions (drives the month counts for the year view). */
  occasions: Occasion[];
  /** The current week anchor (set by the schedule page's week navigation). */
  setCurrentWeekStart: (weekStart: string) => void;
}

export interface UseScheduleViewReturn {
  /** Which view is shown; the page branches on this. */
  view: ScheduleView;
  setView: (view: ScheduleView) => void;
  /** Month-view anchor (0-based month). */
  monthAnchor: YearMonth;
  /** Year-view anchor. */
  year: number;
  /** Per-month occasion counts for the year view (index = 0-based month). */
  monthCounts: number[];
  handlePrevMonth: () => void;
  handleNextMonth: () => void;
  handleMonthToday: () => void;
  handlePrevYear: () => void;
  handleNextYear: () => void;
  handleYearToday: () => void;
  /** (Month view) drill into the Week view for the clicked date. */
  handleDayClick: (dateStr: string) => void;
  /** (Year view) drill into the Month view for the clicked month. */
  handleMonthClick: (month: number) => void;
}

export function useScheduleView({
  occasions,
  setCurrentWeekStart,
}: UseScheduleViewOptions): UseScheduleViewReturn {
  const now = new Date();
  const [view, setView] = useState<ScheduleView>('week');
  const [monthAnchor, setMonthAnchor] = useState<YearMonth>({
    year: now.getFullYear(),
    month: now.getMonth(),
  });
  const [year, setYear] = useState<number>(now.getFullYear());

  const monthCounts = useMemo(() => occasionsByMonth(occasions, year), [occasions, year]);

  const handlePrevMonth = useCallback(
    () => setMonthAnchor((a) => shiftMonth(a.year, a.month, -1)),
    [],
  );
  const handleNextMonth = useCallback(
    () => setMonthAnchor((a) => shiftMonth(a.year, a.month, 1)),
    [],
  );
  const handleMonthToday = useCallback(() => {
    const d = new Date();
    setMonthAnchor({ year: d.getFullYear(), month: d.getMonth() });
  }, []);

  const handlePrevYear = useCallback(() => setYear((y) => shiftYear(y, -1)), []);
  const handleNextYear = useCallback(() => setYear((y) => shiftYear(y, 1)), []);
  const handleYearToday = useCallback(() => setYear(new Date().getFullYear()), []);

  // Drill-down: (month view) a day → that week; (year view) a month → that month.
  const handleDayClick = useCallback(
    (dateStr: string) => {
      setCurrentWeekStart(getWeekStartStr(new Date(dateStr + 'T00:00:00')));
      setView('week');
    },
    [setCurrentWeekStart],
  );
  const handleMonthClick = useCallback(
    (month: number) => {
      setMonthAnchor({ year, month });
      setView('month');
    },
    [year],
  );

  return {
    view,
    setView,
    monthAnchor,
    year,
    monthCounts,
    handlePrevMonth,
    handleNextMonth,
    handleMonthToday,
    handlePrevYear,
    handleNextYear,
    handleYearToday,
    handleDayClick,
    handleMonthClick,
  };
}

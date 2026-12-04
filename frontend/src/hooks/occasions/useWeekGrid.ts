import { useMemo } from 'react';
import type { TimeEvent } from '../../types';
import { getWeekDates, formatDateRange } from '../../utils/schedule/scheduleLayout';
import { localDateStr } from '../../utils/timezone';

/**
 * Derives week grid layout data (dates, labels, events-by-date) from
 * `events` and `currentWeekStart`.
 *
 * Does NOT return `today` / `todayStr` — those are computed at render time
 * by the consuming component so they are always fresh (a `Date` captured
 * here would go stale if the component stays mounted across midnight).
 */
export function useWeekGrid(events: TimeEvent[], currentWeekStart: string) {
  const weekDates = useMemo(
    () => getWeekDates(new Date(currentWeekStart + 'T00:00:00')),
    [currentWeekStart],
  );

  const weekLabel = formatDateRange(weekDates);

  const weekDatesStr = useMemo(() => weekDates.map((d) => localDateStr(d)), [weekDates]);

  const eventsByDate = useMemo(() => {
    const map: Record<string, TimeEvent[]> = {};
    weekDatesStr.forEach((ds) => {
      map[ds] = [];
    });
    events.forEach((e) => {
      if (map[e.date]) map[e.date] = [...map[e.date], e];
    });
    return map;
  }, [events, weekDatesStr]);

  return { weekDates, weekDatesStr, eventsByDate, weekLabel };
}

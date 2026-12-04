/**
 * Manages date/time form state for an occasion's start and end.
 *
 * Converts between the 24-hour ISO strings stored on the server and the
 * 12-hour + AM/PM representation used by the `<select>`-based time picker in
 * `EditOccasion` / `DateTimeRow`.
 *
 * Contract:
 *   - `time` state is always a 12-hour `"HH:MM"` string (e.g. `"09:00"`).
 *   - `period` state is `"AM"` or `"PM"`.
 *   - State is grouped into `{ start, end }`, each a `{ date, time, period }`
 *     object, with a single `update*` patch setter — so consumers pass one
 *     field object to `DateTimeRow` instead of ~12 flat props.
 *   - `getIsoTimes()` combines them via `dateTimeFieldToIso` and returns
 *     `{ startAt, endAt }` as ISO-8601 strings ready for the API.
 *   - When an `existingOccasion` is provided, state is initialized from its
 *     `startAt` / `endAt`. Otherwise it falls back to the explicit initial
 *     values passed by the caller (24-hour `HH:MM`, converted here), then
 *     today's date + sensible defaults.
 *
 * No router imports: the caller is responsible for extracting any
 * query-string values and passing them as plain strings.
 */
import { useState, useCallback } from 'react';
import type { Occasion } from '../../types';
import {
  toLocalDateComponents,
  to12hComponents,
  localDateStr,
  dateTimeFieldToIso,
} from '../../utils/timezone';
import type { DateTimeField, DateTimeFieldPatch } from '../../utils/timezone';

/**
 * Initial values for the date-time fields, provided by the caller.
 * Dates are `YYYY-MM-DD`; times are 24-hour `HH:MM` (converted to the
 * 12-hour form + AM/PM via `to12hComponents`). All fields are optional;
 * missing values fall back to today + defaults.
 */
export interface OccasionDateTimeInit {
  /** Initial start date (`YYYY-MM-DD`). */
  initialStart?: string;
  /** Initial end date (`YYYY-MM-DD`). */
  initialEnd?: string;
  /** Initial start time, 24-hour `HH:MM` (e.g. `"14:30"`). */
  initialStartTime?: string;
  /** Initial end time, 24-hour `HH:MM` (e.g. `"15:00"`). */
  initialEndTime?: string;
}

export interface UseOccasionDateTimeReturn {
  /** The start date-time field (12-hour form). */
  start: DateTimeField;
  /** The end date-time field (12-hour form). */
  end: DateTimeField;
  /** Apply a partial patch to the start field (date, time, and/or period). */
  updateStart: (patch: DateTimeFieldPatch) => void;
  /** Apply a partial patch to the end field (date, time, and/or period). */
  updateEnd: (patch: DateTimeFieldPatch) => void;
  /** Combine the fields into ISO-8601 strings for the API. */
  getIsoTimes: () => { startAt: string; endAt: string };
}

export function useOccasionDateTime(
  existingOccasion?: Occasion | null,
  init?: OccasionDateTimeInit,
): UseOccasionDateTimeReturn {
  const { initialStart, initialEnd, initialStartTime, initialEndTime } = init ?? {};

  const startComponents = existingOccasion ? toLocalDateComponents(existingOccasion.startAt) : null;
  const endComponents = existingOccasion ? toLocalDateComponents(existingOccasion.endAt) : null;

  // Prefer the existing occasion's own times; otherwise derive the 12-hour
  // time + AM/PM period from the caller's initial values (24-hour `HH:MM`);
  // else fall back to sensible defaults so a fresh form is always usable.
  const start12 = startComponents?.time
    ? to12hComponents(startComponents.time)
    : initialStartTime
      ? to12hComponents(initialStartTime)
      : null;
  const end12 = endComponents?.time
    ? to12hComponents(endComponents.time)
    : initialEndTime
      ? to12hComponents(initialEndTime)
      : null;

  const [start, setStart] = useState<DateTimeField>({
    date: startComponents?.date || initialStart || localDateStr(),
    time: start12?.time || '09:00',
    period: start12?.period || 'AM',
  });

  const [end, setEnd] = useState<DateTimeField>({
    date: endComponents?.date || initialEnd || localDateStr(),
    time: end12?.time || '10:00',
    period: end12?.period || 'AM',
  });

  /** Apply a partial patch to the start field (date, time, and/or period). */
  const updateStart = useCallback((patch: DateTimeFieldPatch) => {
    setStart((prev) => ({ ...prev, ...patch }));
  }, []);

  /** Apply a partial patch to the end field (date, time, and/or period). */
  const updateEnd = useCallback((patch: DateTimeFieldPatch) => {
    setEnd((prev) => ({ ...prev, ...patch }));
  }, []);

  /** Combine the start/end fields into ISO-8601 strings for the API. */
  const getIsoTimes = useCallback(() => {
    return { startAt: dateTimeFieldToIso(start), endAt: dateTimeFieldToIso(end) };
  }, [start, end]);

  return { start, end, updateStart, updateEnd, getIsoTimes };
}

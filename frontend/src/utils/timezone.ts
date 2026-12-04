/**
 * Utility functions for timezone-aware datetime handling.
 *
 * Backend stores datetimes as PostgreSQL TIMESTAMPTZ (UTC internally).
 * Frontend displays times in the user's local timezone.
 *
 * The functions here are the single source of truth for converting between
 * ISO-8601 strings (API form) and the local `date`/`time` components used by
 * HTML inputs, plus a small set of display formatters shared across pages.
 *
 * Building an API datetime string from local components goes through
 * `localToIso` — it preserves the local wall-clock time and appends the
 * current UTC offset, so the backend (TIMESTAMPTZ) round-trips correctly.
 * Using `Date.toISOString()` here would serialize to UTC and can shift the
 * calendar day by an hour for non-UTC timezones; avoid it for this purpose.
 */

/**
 * Build the local `"YYYY-MM-DD"` string from a `Date`'s local components
 * (never `Date.toISOString()`, which serializes to UTC and could shift the
 * calendar day). Shared by `localDateStr` and `toLocalDateComponents` so the
 * formatting lives in exactly one place.
 */
function formatYMD(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

/**
 * The default `{ date, time }` (today at 08:00) returned when a datetime is
 * absent or unparseable — the single source of truth for that fallback.
 */
function defaultDateComponents(): { date: string; time: string } {
  return { date: formatYMD(new Date()), time: '08:00' };
}

/**
 * Build the local `"YYYY-MM-DD"` string for a `Date` (default: today) using
 * the browser's local components, not UTC.
 */
export function localDateStr(date: Date = new Date()): string {
  return formatYMD(date);
}

/**
 * Build a full ISO-8601 API datetime string (with the current UTC offset)
 * from a local `"YYYY-MM-DD"` date plus 24-hour `hour` / `minute`.
 *
 * @example
 * localToIso("2026-07-19", 9, 0)   // "2026-07-19T09:00:00+04:00"
 * localToIso("2026-07-19", 13, 30) // "2026-07-19T13:30:00+04:00"
 */
export function localToIso(dateStr: string, hour: number, minute: number): string {
  const hh = String(hour).padStart(2, '0');
  const mm = String(minute).padStart(2, '0');
  return `${dateStr}T${hh}:${mm}:00${getTzOffset()}`;
}

/**
 * Convert an ISO datetime string (from backend) to local time components.
 * Returns `{ date: 'YYYY-MM-DD', time: 'HH:MM' }` for use in HTML
 * date/time inputs. Falls back to today at 08:00 when the input is absent
 * or unparseable.
 */
export function toLocalDateComponents(isoString: string | null | undefined): {
  date: string;
  time: string;
} {
  if (!isoString) return defaultDateComponents();
  const date = new Date(isoString);
  if (isNaN(date.getTime())) return defaultDateComponents();
  const h = String(date.getHours()).padStart(2, '0');
  const min = String(date.getMinutes()).padStart(2, '0');
  return { date: formatYMD(date), time: `${h}:${min}` };
}

/**
 * Format an ISO datetime string as a local date, e.g. "July 19, 2026".
 * Returns an em dash when the input is absent or unparseable.
 */
export function formatLocalDate(isoString: string | null | undefined): string {
  if (!isoString) return '—';
  const d = new Date(isoString);
  if (isNaN(d.getTime())) return '—';
  return d.toLocaleDateString(undefined, {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
  });
}

/**
 * Format a `Date` (default: now) as a long "day month year" string, e.g.
 * "19 July 2026" (en-GB order). Used to seed the habit-proof post title.
 */
export function formatLongDate(date: Date = new Date()): string {
  return date.toLocaleDateString('en-GB', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });
}

/**
 * Format an ISO datetime string as a local "HH:MM" time (locale-default
 * 12/24-hour convention). Returns an em dash when the input is absent or
 * unparseable.
 */
export function formatLocalTime(isoString: string | null | undefined): string {
  if (!isoString) return '—';
  const d = new Date(isoString);
  if (isNaN(d.getTime())) return '—';
  return d.toLocaleTimeString(undefined, {
    hour: '2-digit',
    minute: '2-digit',
  });
}

/**
 * Format an ISO datetime string as a local "date, time" string, e.g.
 * "July 19, 2026, 14:30". Returns an em dash when the input is absent.
 */
export function formatLocalDateTime(isoString: string | null | undefined): string {
  if (!isoString) return '—';
  const d = new Date(isoString);
  if (isNaN(d.getTime())) return '—';
  const date = d.toLocaleDateString(undefined, { year: 'numeric', month: 'long', day: 'numeric' });
  const time = d.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
  return `${date}, ${time}`;
}

/**
 * Convert a 12-hour time + AM/PM period to a 24-hour `"HH:MM"` string.
 *
 * @example
 * amPmTo24h("09", "00", "AM") // "09:00"
 * amPmTo24h("12", "00", "PM") // "12:00"
 * amPmTo24h("01", "30", "PM") // "13:30"
 * amPmTo24h("12", "00", "AM") // "00:00"
 */
export function amPmTo24h(hour: string, minute: string, period: 'AM' | 'PM'): string {
  let hour24 = parseInt(hour, 10);
  if (period === 'PM' && hour24 !== 12) hour24 += 12;
  if (period === 'AM' && hour24 === 12) hour24 = 0;
  return `${String(hour24).padStart(2, '0')}:${minute}`;
}

/**
 * Convert a 24-hour `"HH:MM"` string to 12-hour time + AM/PM period.
 *
 * @example
 * to12hComponents("09:00") // { time: "09:00", period: "AM" }
 * to12hComponents("14:30") // { time: "02:30", period: "PM" }
 * to12hComponents("00:15") // { time: "12:15", period: "AM" }
 */
export function to12hComponents(time24: string): { time: string; period: 'AM' | 'PM' } {
  const [hourStr, minuteStr] = time24.split(':');
  const hour24 = parseInt(hourStr, 10);
  const period: 'AM' | 'PM' = hour24 >= 12 ? 'PM' : 'AM';
  const hour12 = hour24 === 0 ? 12 : hour24 > 12 ? hour24 - 12 : hour24;
  return { time: `${String(hour12).padStart(2, '0')}:${minuteStr}`, period };
}

/**
 * Compute the UTC offset string (e.g. "+04:00") for the current timezone.
 */
export function getTzOffset(): string {
  const offsetMin = -new Date().getTimezoneOffset();
  const sign = offsetMin >= 0 ? '+' : '-';
  const abs = Math.abs(offsetMin);
  const hh = String(Math.floor(abs / 60)).padStart(2, '0');
  const mm = String(abs % 60).padStart(2, '0');
  return `${sign}${hh}:${mm}`;
}

/**
 * Get the start-of-week (Sunday) as a local `"YYYY-MM-DD"` string.
 *
 * Built from local components (never `Date.toISOString()`) so the calendar
 * day is preserved regardless of the host timezone — matching the rest of this
 * module and the app's "no toISOString for local dates" rule. Useful for
 * initializing a weekly grid's "current week" state.
 */
export function getWeekStartStr(reference: Date = new Date()): string {
  const d = new Date(reference);
  d.setDate(d.getDate() - d.getDay());
  return localDateStr(d);
}

/**
 * Format a 24-hour `hour`/`minute` as a zero-padded `"HH:MM"` string
 * (e.g. 9 → "09:00"). Used to build URL/time values from grid or form values.
 */
export function formatHourMinute(hour: number, minute: number): string {
  return `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;
}

/**
 * One end (start or end) of a datetime field, in the 12-hour form used by the
 * `<select>`-based time picker. Grouping date + time + period into one object
 * lets a form pass a single field to a row component instead of ~6 flat props.
 */
export interface DateTimeField {
  /** Local calendar day as `YYYY-MM-DD`. */
  date: string;
  /** 12-hour time as `"HH:MM"` (e.g. `"09:00"`). */
  time: string;
  period: 'AM' | 'PM';
}

/** A partial update to a single `DateTimeField` (any subset of the fields). */
export type DateTimeFieldPatch = Partial<DateTimeField>;

/**
 * Convert a 12-hour `DateTimeField` into an ISO-8601 API datetime string
 * (with the current UTC offset), ready for the backend. Pure + unit-testable.
 */
export function dateTimeFieldToIso(field: DateTimeField): string {
  const [hour, minute] = field.time.split(':');
  const [h, m] = amPmTo24h(hour, minute, field.period).split(':').map(Number);
  return localToIso(field.date, h, m);
}

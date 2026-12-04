/**
 * Pure URL builders for schedule ↔ occasion-edit navigation.
 *
 * The query-string shape (`returnTo`, `occasionId`, `start`/`end`,
 * `startTime`/`endTime`) is defined once here and shared by `useSchedulePage`
 * (add/edit events) and `OccasionDetail` (edit link), so it can't drift
 * between the two call sites.
 */

export interface EditOccasionNav {
  /** Edit an existing occasion by id (mutually exclusive with the time fields). */
  occasionId?: string;
  /** New occasion: prefill the start date (YYYY-MM-DD). */
  start?: string;
  /** New occasion: prefill the end date (YYYY-MM-DD). */
  end?: string;
  /** New occasion: prefill the start time (display string, e.g. "6:00 AM"). */
  startTime?: string;
  /** New occasion: prefill the end time (display string, e.g. "7:00 AM"). */
  endTime?: string;
  /**
   * Where to return after save/cancel. Pass the RAW `location.pathname +
   * location.search`; this builder encodes it. The edit page reads it back via
   * `URLSearchParams.get`.
   */
  returnTo?: string;
}

/**
 * Build the `/schedule/edit?...` URL, including only the fields that are set.
 */
export function buildEditOccasionUrl(nav: EditOccasionNav): string {
  const params: string[] = [];
  if (nav.occasionId !== undefined) params.push(`occasionId=${nav.occasionId}`);
  if (nav.returnTo !== undefined) params.push(`returnTo=${encodeURIComponent(nav.returnTo)}`);
  if (nav.start !== undefined) params.push(`start=${nav.start}`);
  if (nav.end !== undefined) params.push(`end=${nav.end}`);
  if (nav.startTime !== undefined) params.push(`startTime=${nav.startTime}`);
  if (nav.endTime !== undefined) params.push(`endTime=${nav.endTime}`);
  return `/schedule/edit${params.length > 0 ? `?${params.join('&')}` : ''}`;
}

/**
 * Reactive `window.matchMedia` subscription.
 *
 * Lets a component branch on a media query in JS (e.g. mobile vs. desktop
 * layout) to complement the `@media` rules used in the CSS. Built on
 * `useSyncExternalStore`, so it re-renders exactly when the query result
 * changes and is safe against tearing.
 *
 * The query strings themselves live in `utils/breakpoints.ts` — the single
 * source of truth for the mobile boundary — so keep them there, not here.
 *
 * @param query - a valid CSS media-query string, e.g. `(max-width: 768px)`.
 * @returns `true` while the query matches the current viewport.
 *
 * @example
 * const isMobile = useIsMobile();
 * return isMobile ? <MobileLayout /> : <DesktopLayout />;
 */
import { useCallback, useSyncExternalStore } from 'react';
import { MOBILE_QUERY, SCHEDULE_GRID_QUERY } from '../../utils/breakpoints';

// Re-exported so existing importers and docs can keep referring to the query
// constants from this module; their single definition is in utils/breakpoints.
export { MOBILE_QUERY, SCHEDULE_GRID_QUERY } from '../../utils/breakpoints';

function subscribe(query: string, callback: () => void): () => void {
  const mql = window.matchMedia(query);
  mql.addEventListener('change', callback);
  return () => mql.removeEventListener('change', callback);
}

/**
 * Returns `true` while the given CSS media query matches the viewport,
 * re-rendering whenever it changes. SSR-safe (resolves to `false` when
 * `window` is unavailable).
 */
export function useMediaQuery(query: string): boolean {
  const subscribeCb = useCallback((callback: () => void) => subscribe(query, callback), [query]);
  const getSnapshotCb = useCallback(() => window.matchMedia(query).matches, [query]);
  const getServerSnapshotCb = useCallback(() => false, []);

  return useSyncExternalStore(subscribeCb, getSnapshotCb, getServerSnapshotCb);
}

/** Convenience: `true` on small (mobile) viewports. */
export function useIsMobile(): boolean {
  return useMediaQuery(MOBILE_QUERY);
}

/**
 * True when the viewport is wide enough for the full 7-day weekly grid.
 * Below it, `Schedule` falls back to the single-day view (see `WeeklyGrid`),
 * which keeps the calendar usable on phones.
 */
export function useScheduleGrid(): boolean {
  return useMediaQuery(SCHEDULE_GRID_QUERY);
}

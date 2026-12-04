/**
 * Client-side infinite scroll: show the first `pageSize` items of an already
 * loaded (in-memory) list, and `showMore()` extends the visible window by
 * another `pageSize` items as the user scrolls.
 *
 * Use this for lists whose data is fetched in one go and filtered / sorted
 * client-side (errands, search, favourites) — in contrast to
 * `usePagedResource`, which accumulates pages fetched from the server. Both
 * pair with `InfiniteScrollSentinel` + `hasMore`.
 *
 * `visibleCount` resets to a single page whenever the underlying `list`
 * reference changes (a new fetch or a filter change), so you never see a
 * stale window over a fresh list.
 *
 * @param list       the full, ordered list to window over (stable reference).
 * @param pageSize   how many items are revealed per scroll step (default 10).
 *
 * @example
 * const { visibleItems, hasMore, loadingMore, showMore } =
 *   useVisibleWindow(filtered, 10);
 * // render `visibleItems`; below the list:
 * // <InfiniteScrollSentinel onLoadMore={showMore} disabled={!hasMore} />
 */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

/** Result of the visible-window over an in-memory list. */
export interface VisibleWindowState<T> {
  /** The first `visibleCount` items of `list` (the part the page renders). */
  visibleItems: T[];
  /** True while the window is smaller than the list (there is more to reveal). */
  hasMore: boolean;
  /** True briefly after a `showMore` (drives an "expanding" spinner if desired). */
  loadingMore: boolean;
  /** Total items in the full list. */
  total: number;
  /** Reveal the next `pageSize` items (no-op when `hasMore` is false). */
  showMore: () => void;
}

export function useVisibleWindow<T>(list: readonly T[], pageSize = 10): VisibleWindowState<T> {
  const total = list.length;
  const [visibleCount, setVisibleCount] = useState(pageSize);
  const [expanding, setExpanding] = useState(false);
  const expandTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  // Reset the window to one page whenever the underlying list changes (a new
  // fetch resolved, or a filter re-sorted it) so we never show a stale window.
  useEffect(() => {
    setVisibleCount(pageSize);
    setExpanding(false);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [list]);

  // Clean up the pending "expanding" timeout on unmount.
  useEffect(() => {
    return () => {
      if (expandTimer.current) clearTimeout(expandTimer.current);
    };
  }, []);

  const visibleItems = useMemo(() => list.slice(0, visibleCount), [list, visibleCount]);
  const hasMore = visibleCount < total;

  const showMore = useCallback(() => {
    if (visibleCount >= total) return;
    setExpanding(true);
    setVisibleCount((n) => Math.min(total, n + pageSize));
    if (expandTimer.current) clearTimeout(expandTimer.current);
    expandTimer.current = setTimeout(() => setExpanding(false), 120);
  }, [visibleCount, total, pageSize]);

  return { visibleItems, hasMore, loadingMore: expanding, total, showMore };
}

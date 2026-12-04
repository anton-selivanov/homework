/**
 * Reusable hook for a server-paged list with infinite scroll.
 *
 * Loads page 0 on mount (and whenever `deps` / `enabled` / a `refetch` change,
 * discarding anything loaded so far), then appends further pages on demand via
 * `loadMore()` — the page renders an `InfiniteScrollSentinel` wired to it.
 * `hasMore` mirrors the server's stop flag, so the sentinel goes quiet exactly
 * when the last page is in.
 *
 * Correctness under rapid/interleaved triggers (a sentinel firing twice, a
 * filter changing mid-flight) comes from a session token: every load bumps it,
 * and a response that no longer matches the current session is dropped — the
 * same "latest wins" idiom `useFetchResource` uses with `AbortController`.
 *
 * @param fetchPage - `(page, size) => Promise<PagedResponse<T>>` — the domain
 *                    API call, with the current filters bound in a closure.
 * @param deps      - values to reset + reload on. Must be stable references.
 * @param options   - `{ enabled, pageSize }`; both optional (default `true` /
 *                    `10`). Pass the user's saved page size from settings.
 *
 * @example
 * const { items, loading, error, hasMore, loadingMore, loadMore, refetch } =
 *   usePagedResource(
 *     (page, size) => productsApi.getProducts('post', subjectId, page, size),
 *     [subjectId],
 *     { pageSize: settings.pageSize ?? 10 },
 *   );
 * // below the grid:
 * // <InfiniteScrollSentinel onLoadMore={loadMore} disabled={!hasMore || loadingMore} />
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import type { PagedResponse } from '../../types';

/** The app-wide default page size (mirrors the backend's `Paging.DEFAULT_SIZE`). */
export const DEFAULT_PAGE_SIZE = 10;

/** Result of a paged resource. */
export interface PagedResourceState<T> {
  /** Items accumulated across the loaded pages, in server order. */
  items: T[];
  /** The first page is loading (render the loading state). */
  loading: boolean;
  /** A page after the first is being appended (disable the sentinel). */
  loadingMore: boolean;
  /** A load failure (first page or a follow-up page); `null` when none. */
  error: Error | null;
  /** The server reports a next page — the infinite-scroll stop condition. */
  hasMore: boolean;
  /** The total number of matching items (from the latest response). */
  total: number;
  /** Append the next page; a no-op unless `hasMore` and nothing is in flight. */
  loadMore: () => void;
  /** Discard the accumulated items and load from page 0 (e.g. after a mutation). */
  refetch: () => void;
}

/** Options controlling paging and whether the hook is active. */
export interface UsePagedResourceOptions {
  /** When `false`, no fetch is performed and the state is reset. Default `true`. */
  enabled?: boolean;
  /** Items per page (default {@link DEFAULT_PAGE_SIZE}). */
  pageSize?: number;
}

export function usePagedResource<T>(
  fetchPage: (page: number, size: number) => Promise<PagedResponse<T>>,
  deps: ReadonlyArray<unknown>,
  options: UsePagedResourceOptions = {},
): PagedResourceState<T> {
  const { enabled = true, pageSize = DEFAULT_PAGE_SIZE } = options;

  const [items, setItems] = useState<T[]>([]);
  const [loading, setLoading] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<Error | null>(null);
  const [hasMore, setHasMore] = useState(false);
  const [total, setTotal] = useState(0);
  // Bumped to trigger a refetch without changing `deps`.
  const [refreshKey, setRefreshKey] = useState(0);

  // The mutable paging session — the single source of truth for what is in
  // flight (the state above mirrors it for rendering):
  const session = useRef(0); // bumped by every load; a stale response is dropped
  const next = useRef(0); // the next 0-based page to request
  const more = useRef(false); // the latest server `hasMore`
  const busy = useRef(false); // a follow-up load is in flight (double-trigger guard)

  // Keep the latest fetcher / page size / enabled flag in refs so the load
  // function stays stable and always calls the current closure (same idiom as
  // `useFetchResource`).
  const fetcherRef = useRef(fetchPage);
  fetcherRef.current = fetchPage;
  const pageSizeRef = useRef(pageSize);
  pageSizeRef.current = pageSize;
  const enabledRef = useRef(enabled);
  enabledRef.current = enabled;

  const loadPage = useCallback((reset: boolean) => {
    const my = ++session.current;
    if (reset) {
      next.current = 0;
      setItems([]);
      setError(null);
      setHasMore(false);
      setTotal(0);
      setLoading(true);
    } else {
      busy.current = true;
      setLoadingMore(true);
    }
    fetcherRef
      .current(next.current, pageSizeRef.current)
      .then((res) => {
        if (my !== session.current) return; // superseded by a newer load
        next.current = res.page + 1;
        more.current = res.hasMore;
        setItems((prev) => (reset ? res.items : [...prev, ...res.items]));
        setHasMore(res.hasMore);
        setTotal(res.total);
      })
      .catch((err) => {
        if (my !== session.current) return;
        // A failed first page is the page's load error; a failed follow-up keeps
        // the loaded items but surfaces the error and stops the scroll.
        setError(err instanceof Error ? err : new Error(String(err)));
        more.current = false;
        setHasMore(false);
      })
      .finally(() => {
        if (my !== session.current) return;
        setLoading(false);
        setLoadingMore(false);
      });
  }, []);

  useEffect(() => {
    if (!enabled) {
      session.current += 1; // drop any in-flight response
      next.current = 0;
      more.current = false;
      setItems([]);
      setError(null);
      setHasMore(false);
      setTotal(0);
      return;
    }
    loadPage(true);
    // `fetchPage` / `pageSize` / `enabled` are tracked in refs above; the effect
    // re-runs on `deps` / `enabled` / `refreshKey` only.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, enabled, refreshKey]);

  const loadMore = useCallback(() => {
    if (enabledRef.current && more.current && !busy.current) {
      loadPage(false);
    }
  }, [loadPage]);

  const refetch = useCallback(() => setRefreshKey((k) => k + 1), []);

  return { items, loading, loadingMore, error, hasMore, total, loadMore, refetch };
}

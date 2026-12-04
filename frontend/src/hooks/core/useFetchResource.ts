/**
 * Reusable hook: run an async fetcher, expose `{ data, loading, error, refetch }`.
 *
 * Uses `AbortController` for cancellation (the standard React idiom) instead
 * of the older `fetchId` counter + `useRef` trio. When `enabled` is `false`
 * the hook resets its state and performs no fetch — use this for conditional
 * loads (e.g. "only when an id is present") instead of passing a null dep.
 *
 * @param fetcher - async function returning the resource. Bind/closure over
 *                  the id or filter; no arguments are passed in.
 * @param deps    - values to re-run on. Must be stable references.
 * @param options - `{ enabled }` flag; defaults to `true`.
 *
 * @example
 * const { data, loading, error, refetch } = useFetchResource(
 *   () => api.getOccasionById(Number(id)),
 *   [id],
 *   { enabled: id != null },
 * );
 *
 * // after a mutation:
 * await api.deletePost(id);
 * refetch();
 */
import { useEffect, useState, useCallback, useRef } from 'react';

/**
 * Result of a resource fetch.
 */
export interface FetchResourceState<T> {
  data: T | null;
  loading: boolean;
  error: Error | null;
  /** Manually trigger a re-fetch (e.g. after a mutation). */
  refetch: () => void;
}

/**
 * Options controlling when the fetch runs.
 */
export interface UseFetchResourceOptions {
  /**
   * When `false`, no fetch is performed and the state is reset
   * (`data = null`, `loading = false`, `error = null`). Defaults to `true`.
   */
  enabled?: boolean;
}

export function useFetchResource<T>(
  fetcher: () => Promise<T>,
  deps: ReadonlyArray<unknown>,
  options: UseFetchResourceOptions = {},
): FetchResourceState<T> {
  const { enabled = true } = options;

  const [data, setData] = useState<T | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<Error | null>(null);
  // Bumped to trigger a refetch without changing `deps`.
  const [refreshKey, setRefreshKey] = useState(0);

  // Keep the latest fetcher in a ref so the effect always calls the
  // current closure (avoids stale-closure without listing `fetcher` in deps).
  const fetcherRef = useRef(fetcher);
  fetcherRef.current = fetcher;

  useEffect(() => {
    if (!enabled) {
      setData(null);
      setLoading(false);
      setError(null);
      return;
    }

    const ctrl = new AbortController();
    setLoading(true);
    setError(null);

    fetcherRef
      .current()
      .then((result) => {
        if (!ctrl.signal.aborted) {
          setData(result);
          setLoading(false);
        }
      })
      .catch((err) => {
        if (!ctrl.signal.aborted) {
          setError(err instanceof Error ? err : new Error(String(err)));
          setLoading(false);
        }
      });

    return () => ctrl.abort();
    // `fetcher` is deliberately omitted from the deps below: it is kept current
    // via `fetcherRef` (see above), so the effect only re-runs on
    // `deps` / `enabled` / `refreshKey` — hence the disable on the next line.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, enabled, refreshKey]);

  const refetch = useCallback(() => setRefreshKey((k) => k + 1), []);

  return { data, loading, error, refetch };
}

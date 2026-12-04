/**
 * An IntersectionObserver-based "sentinel" for infinite scroll: when it scrolls
 * into view (and is not `disabled`) it calls `onLoadMore` — pair it with
 * `usePagedResource`, rendering it right after the list.
 *
 * Deliberately stateless about the data: it only watches its own visibility and
 * delegates the fetch decision to the caller (which owns `hasMore` / in-flight
 * state via `disabled`). Safe when `IntersectionObserver` is unavailable (the
 * observer is skipped — the page simply doesn't auto-load).
 */
import { useEffect, useRef } from 'react';
import styles from './InfiniteScrollSentinel.module.css';

export interface InfiniteScrollSentinelProps {
  /** Called when the sentinel enters the viewport (unless `disabled`). */
  onLoadMore: () => void;
  /** Disable the auto-load (e.g. `!hasMore` or a page load in flight). */
  disabled?: boolean;
  /** How far outside the viewport to start loading (default `300px 0px`). */
  rootMargin?: string;
  /** Optional in-sentinel content (e.g. a spinner) while the next page loads. */
  children?: React.ReactNode;
}

export default function InfiniteScrollSentinel({
  onLoadMore,
  disabled = false,
  rootMargin = '300px 0px',
  children,
}: InfiniteScrollSentinelProps) {
  const ref = useRef<HTMLDivElement | null>(null);
  // Keep the latest callback / flag in refs so the observer (created once)
  // always fires the current values without re-subscribing on every render.
  const loadRef = useRef(onLoadMore);
  loadRef.current = onLoadMore;
  const disabledRef = useRef(disabled);
  disabledRef.current = disabled;

  useEffect(() => {
    const node = ref.current;
    if (!node || typeof IntersectionObserver === 'undefined') return;
    const observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (entry.isIntersecting && !disabledRef.current) loadRef.current();
        }
      },
      { rootMargin },
    );
    observer.observe(node);
    return () => observer.disconnect();
  }, [rootMargin]);

  return (
    <div
      ref={ref}
      className={styles.sentinel}
      role={children ? 'status' : undefined}
      aria-hidden={children ? undefined : true}
    >
      {children}
    </div>
  );
}

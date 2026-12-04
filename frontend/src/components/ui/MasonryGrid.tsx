/**
 * MasonryGrid — a multi-column masonry (tetris) layout.
 *
 * Items flow left-to-right, top-to-bottom. Each item keeps its natural height.
 * A synchronous `useLayoutEffect` measures each item's actual rendered height
 * after render, then re-distributes items using a greedy algorithm: process
 * items in original order, place each into the currently-shortest column.
 * Columns are equal width, so a card's height is the same regardless of which
 * column it lands in — one measurement pass suffices.
 *
 * Card heights are NOT assumed to be static: a `ResizeObserver` watches every
 * item wrapper and re-measures + re-distributes whenever a card's height
 * changes (image/PDF aspect ratios applying after load, lazy markdown, a
 * post's content growing after an in-page edit, etc.), so the layout stays
 * balanced instead of going skewed. Only a genuine change in a card's
 * *height* (not its position) triggers a re-distribution, which is also what
 * stops the loop: moving a card between equal-width columns changes where it
 * sits, not how tall it is, so the observer settles in one pass.
 */
import { useCallback, useLayoutEffect, useRef, useState, type ReactNode } from 'react';

interface MasonryGridProps {
  children: ReactNode[];
  columns?: number;
  gap?: number;
  className?: string;
}

export default function MasonryGrid({
  children,
  columns = 2,
  gap = 16,
  className = '',
}: MasonryGridProps) {
  const containerRef = useRef<HTMLDivElement>(null);

  // Initial distribution: strict alternating (0→col0, 1→col1, 2→col0, …)
  const [assignments, setAssignments] = useState<number[][]>(() =>
    Array.from({ length: columns }, (_, c) =>
      Array.from({ length: children.length }, (_, i) => i).filter((i) => i % columns === c),
    ),
  );

  // Track the last measured children array to avoid redundant re-measurement.
  const lastMeasured = useRef<ReactNode[]>([]);

  // Last known per-index item heights (the grid's "belief"). Used both by the
  // initial measurement pass and by the ResizeObserver to decide whether a
  // re-distribution is actually needed (sub-pixel / no-op resizes are ignored).
  const heightMap = useRef<Map<number, number>>(new Map());

  // Re-reads every wrapper's height into `heightMap`; returns true only if at
  // least one card's height actually changed vs. the grid's last belief. This
  // is what keeps the ResizeObserver from looping: redistributing (moving a
  // card to another equal-width column) fires the observer, but the heights
  // are identical, so no second re-distribution happens.
  const measureHeights = (container: HTMLDivElement) => {
    let changed = false;
    // Each item wrapper carries data-mg-idx = its original index in `children`.
    container.querySelectorAll<HTMLElement>('[data-mg-idx]').forEach((el) => {
      const idx = Number(el.dataset.mgIdx);
      const h = el.offsetHeight;
      if (heightMap.current.get(idx) !== h) changed = true;
      heightMap.current.set(idx, h);
    });
    return changed;
  };

  const redistribute = useCallback(
    (count: number, cols: number) => {
      // Greedy: process items in original order (0, 1, 2, …), place each into
      // the currently-shortest column.
      const colHeights = new Array(cols).fill(0);
      const result: number[][] = Array.from({ length: cols }, () => []);

      for (let i = 0; i < count; i++) {
        const h = heightMap.current.get(i) ?? 0;
        let shortest = 0;
        for (let c = 1; c < cols; c++) {
          if (colHeights[c] < colHeights[shortest]) shortest = c;
        }
        result[shortest].push(i);
        colHeights[shortest] += h + gap;
      }

      return result;
    },
    [gap],
  );

  useLayoutEffect(() => {
    const container = containerRef.current;
    if (!container || children.length === 0) return;
    if (lastMeasured.current === children) return;

    measureHeights(container);
    lastMeasured.current = children;
    setAssignments(redistribute(children.length, columns));
  }, [children, columns, gap, redistribute]);

  // Recalculate whenever a card's rendered height actually changes. A post
  // edited while the list is open (or any media/late-rendered content) grows
  // or shrinks its wrapper — without this the columns stay laid out with the
  // stale heights and the page looks skewed. Debounced via rAF so a batch of
  // resizes collapses into one re-distribution.
  useLayoutEffect(() => {
    const container = containerRef.current;
    if (!container || children.length === 0) return;
    if (typeof ResizeObserver !== 'function') return;

    const items = Array.from(container.querySelectorAll<HTMLElement>('[data-mg-idx]'));
    if (items.length === 0) return;

    let raf = 0;
    const onResize = () => {
      const changed = measureHeights(container);
      if (lastMeasured.current !== children) return; // the list itself changed;
      // its own effect re-lays out
      if (!changed) return; // only its position moved, height unchanged
      setAssignments(redistribute(children.length, columns));
    };
    const observer = new ResizeObserver(() => {
      if (raf) return;
      raf = requestAnimationFrame(() => {
        raf = 0;
        onResize();
      });
    });
    items.forEach((el) => observer.observe(el));
    return () => {
      if (raf) cancelAnimationFrame(raf);
      observer.disconnect();
    };
  }, [children, columns, gap, redistribute]);

  return (
    <div
      ref={containerRef}
      className={className}
      style={{ display: 'flex', gap: `${gap}px`, alignItems: 'flex-start' }}
    >
      {assignments.map((col, ci) => (
        <div
          key={ci}
          style={{
            flex: 1,
            minWidth: 0,
            display: 'flex',
            flexDirection: 'column',
            gap: `${gap}px`,
          }}
        >
          {col.map((i) => (
            <div key={i} data-mg-idx={i} style={{ minWidth: 0 }}>
              {children[i]}
            </div>
          ))}
        </div>
      ))}
    </div>
  );
}

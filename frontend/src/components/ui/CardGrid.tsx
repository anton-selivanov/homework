/**
 * CardGrid — the shared "list of cards" renderer.
 *
 * Centralises the pattern repeated in PostsList, QuizList, ErrandList,
 * Favorites, and Search: an optional empty state, a masonry grid (2+ columns)
 * or plain flex (1 column), and an optional infinite-scroll sentinel.
 *
 * Pure presentational + layout: the caller supplies the card elements and the
 * scroll/empty state; the component owns the column-count branching and the
 * grid/scroll wrapper.
 */
import type { ReactNode } from 'react';
import MasonryGrid from './MasonryGrid';
import InfiniteScrollSentinel from './InfiniteScrollSentinel';

export interface CardGridProps {
  /** The array of card elements to render (already keyed). */
  children: ReactNode[];
  /** Effective column count: 1 → plain flex; 2–4 → masonry grid. */
  columns: number;
  /** Gap between cards in px (default 16). */
  gap?: number;
  /** When `children` is empty, renders this instead (e.g. an `EmptyState`). */
  empty?: ReactNode;
  /** Whether more items can be loaded (shows the scroll sentinel). */
  hasMore?: boolean;
  /** Whether a load-more is in flight (disables the sentinel). */
  loadingMore?: boolean;
  /** Trigger to load more items. */
  onLoadMore?: () => void;
}

export default function CardGrid({
  children,
  columns,
  gap = 16,
  empty,
  hasMore,
  loadingMore,
  onLoadMore,
}: CardGridProps) {
  if (children.length === 0) {
    return empty ? <>{empty}</> : null;
  }

  return (
    <>
      {columns > 1 ? (
        <MasonryGrid columns={columns} gap={gap}>
          {children}
        </MasonryGrid>
      ) : (
        children
      )}
      {hasMore && onLoadMore && (
        <InfiniteScrollSentinel onLoadMore={onLoadMore} disabled={loadingMore} />
      )}
    </>
  );
}

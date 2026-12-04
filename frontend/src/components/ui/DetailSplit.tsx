/**
 * DetailSplit — the shared "main content + aside" grid used by all four
 * detail pages (Post, Occasion, Quiz, Errand).
 *
 * Stacked at 1 column; at 2+ columns a fluid main track + a 360px side track.
 * The `active` flag (true when `columns > 1`) resets the stacked-mode divider
 * that CommentSection applies so the side panel sits flush with the content.
 *
 * Pure presentational + layout: the caller supplies the grid columns (from
 * `detailSplitColumns`) and the gap; the component owns the grid shape and
 * the active-mode reset.
 */
import type { ReactNode } from 'react';
import styles from './DetailSplit.module.css';

export interface DetailSplitProps {
  children: ReactNode;
  /** True when multi-column (2+), so the stacked-mode divider is reset. */
  active: boolean;
  /** The grid gap in px (default 24). */
  gap?: number;
  /** The `grid-template-columns` value (from `detailSplitColumns`). */
  gridTemplateColumns: string;
  /** Extra class on the wrapper (rarely needed). */
  className?: string;
}

export default function DetailSplit({
  children,
  active,
  gap = 24,
  gridTemplateColumns,
  className,
}: DetailSplitProps) {
  const classes = [styles.split, active ? styles.splitActive : undefined, className]
    .filter(Boolean)
    .join(' ');
  return (
    <div className={classes} style={{ gridTemplateColumns, gap: `${gap}px` }}>
      {children}
    </div>
  );
}

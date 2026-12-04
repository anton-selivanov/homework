/**
 * The shared "card footer / meta line" — the hairline-topped, muted row of small
 * items (Author · Created · Subject) that list cards and detail pages used to
 * each hand-roll with their own `.meta` / `.cardFooter` / `.sealedNote` CSS
 * (PostCard, ErrandList, PostDetail, and the two sealed-errand notes). One look
 * for the app's quiet metadata rows, so they can't drift.
 *
 * Two tiers:
 *   - default — the detail look (13px, secondary text; items wrap with gaps),
 *   - `compact` — the list-card look (12px, muted text).
 * `spread` spaces the items to the edges (the "Due … Kind" card footer) instead
 * of packing them to the left. Presentational only — the caller passes its own
 * items (spans / links) or a single note (text).
 */
import type { ReactNode } from 'react';
import styles from './MetaRow.module.css';

export interface MetaRowProps {
  /** The meta items (spans, links) — or a single note (plain text). */
  children: ReactNode;
  /** Space the items to the edges (the "Due … Kind" card footer). */
  spread?: boolean;
  /** The compact list-card look (12px, muted) vs. the default detail look. */
  compact?: boolean;
  /** Extra class (layout tweaks). */
  className?: string;
}

export default function MetaRow({
  children,
  spread = false,
  compact = false,
  className,
}: MetaRowProps) {
  const classes = [
    styles.metaRow,
    compact ? styles.compact : undefined,
    spread ? styles.spread : undefined,
    className,
  ]
    .filter(Boolean)
    .join(' ');
  return <div className={classes}>{children}</div>;
}

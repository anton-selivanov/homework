/**
 * The shared section heading — the `<h2>` + optional "(N)" count badge +
 * optional right-hand actions that content sections (comments, the quiz
 * question list, …) used to each hand-roll with their own `.header` /
 * `.sectionTitle` CSS. One look for a section's top row across the whole
 * app. The count badge renders only when `count > 0` (an empty section shows
 * its `EmptyState` instead, so "(0)" would be noise). Presentational only —
 * the caller keeps its own action nodes (links / buttons).
 */
import type { ReactNode } from 'react';
import styles from './SectionHeader.module.css';

export interface SectionHeaderProps {
  /** The section title (e.g. "Questions" or "💬 Comments"). */
  title: ReactNode;
  /** Optional item count — rendered as a muted "(N)" badge after the title (omitted when 0). */
  count?: number;
  /** Optional right-hand action group (a "Full editor ↗" link, buttons, …). */
  actions?: ReactNode;
  /** Extra class (layout tweaks, e.g. a different bottom margin). */
  className?: string;
}

export default function SectionHeader({ title, count, actions, className }: SectionHeaderProps) {
  return (
    <header className={[styles.header, className].filter(Boolean).join(' ')}>
      <h2 className={styles.title}>
        {title}
        {count != null && count > 0 && <span className={styles.count}> ({count})</span>}
      </h2>
      {actions != null && <div className={styles.actions}>{actions}</div>}
    </header>
  );
}

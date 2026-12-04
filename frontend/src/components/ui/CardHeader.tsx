/**
 * The shared list-card header row — the `<h3>` title + optional subject pill +
 * optional right-hand action cluster that the post / errand / quiz list cards
 * each used to hand-roll with their own `.cardHeader` / `.cardTitle` CSS.
 * One look for a card's top row across the whole app.
 *
 * `title` may hold leading pills (the ⚑ report / 💬 comment `Badge`s on
 * PostCard) and/or a clickable title control (PostCard's accessible "open"
 * button). `subject` is usually a `SubjectBadge`; `actions` is the
 * right-aligned cluster (a `MoreMenu`, an `IconButton`, …).
 *
 * Presentational only — React + a CSS module, no app-specific imports — per
 * the `ui/` conventions.
 */
import type { ReactNode } from 'react';
import styles from './CardHeader.module.css';

export interface CardHeaderProps {
  /** The card title, rendered as an `<h3>`. */
  title: ReactNode;
  /** A pill right after the title (usually a `SubjectBadge`). */
  subject?: ReactNode;
  /** A right-aligned action cluster (a `MoreMenu`, an `IconButton`, …). */
  actions?: ReactNode;
  /** Extra class on the row. */
  className?: string;
  /** Extra class on the `<h3>` (e.g. an archived-card dimming rule). */
  titleClassName?: string;
}

export default function CardHeader({
  title,
  subject,
  actions,
  className,
  titleClassName,
}: CardHeaderProps) {
  return (
    <header className={[styles.header, className].filter(Boolean).join(' ')}>
      <h3 className={[styles.title, titleClassName].filter(Boolean).join(' ')}>{title}</h3>
      {subject != null && <span className={styles.subject}>{subject}</span>}
      {actions != null && <div className={styles.actions}>{actions}</div>}
    </header>
  );
}

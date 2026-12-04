/**
 * The "open the report post" pill — the indigo link (⚡ Report → / View proof →)
 * that the errand surfaces used to each hand-roll as an identical `.reportLink`
 * `<Link>` (the `ErrandInfoBar`, the habit "completed" row in `HabitSection`,
 * and the sealed `SealedErrandView`). One look + one place for the app's
 * auto-generated-report deep link, so it can't drift. Presentational only —
 * the caller supplies the label.
 */
import { Link } from 'react-router-dom';
import type { ReactNode } from 'react';
import styles from './ReportLink.module.css';

export interface ReportLinkProps {
  /** The report post id (builds the `/posts/:id` target). */
  postId: string;
  /** The visible label (e.g. "⚡ Report →", "View proof →", "⚑ Report"). */
  children: ReactNode;
  /** `title` tooltip / accessible description. */
  title?: string;
  /** Extra class (layout tweaks). */
  className?: string;
}

export default function ReportLink({ postId, children, title, className }: ReportLinkProps) {
  const classes = [styles.reportLink, className].filter(Boolean).join(' ');
  return (
    <Link to={`/posts/${postId}`} className={classes} title={title}>
      {children}
    </Link>
  );
}

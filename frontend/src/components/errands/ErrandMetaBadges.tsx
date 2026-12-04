/**
 * The detail-page meta badge row: the subject pill, the assignee, the kind,
 * and (for recurring errands) the recurrence rule.
 *
 * The single owner of this row, shared by the `ErrandDetail` view mode and the
 * sealed `SealedErrandView` so the two renderings of the same errand can't
 * drift (the same "share so renderings don't drift" rule as `ErrandSection`).
 *
 * Presentational only — the surface passes its own subject pill (a
 * `SubjectBadge`) so each keeps its look, and (sealed only) the `Owner` pill +
 * a trailing "⚑ Report" link, via `ownerName` / `trailing`.
 */
import type { ReactNode } from 'react';
import type { Errand } from '../../types';
import styles from './ErrandMetaBadges.module.css';

export interface ErrandMetaBadgesProps {
  /** The errand — the assignee / kind / recurring pills derive from it. */
  errand: Errand;
  /** The subject pill (a `SubjectBadge`); each surface passes its own so it keeps its look. */
  subject: ReactNode;
  /** When provided, render an `Owner: …` pill (the sealed view shows it; the editor view omits it). */
  ownerName?: string;
  /** A trailing element after the last pill (the sealed view's "⚑ Report" link). */
  trailing?: ReactNode;
}

export default function ErrandMetaBadges({
  errand,
  subject,
  ownerName,
  trailing,
}: ErrandMetaBadgesProps) {
  return (
    <div className={styles.badges}>
      {subject}
      <span className={styles.scoreBadge}>Assignee: {errand.assigneeName ?? '—'}</span>
      <span className={styles.scoreBadge}>{errand.kind}</span>
      {errand.isRecurring && (
        <span className={styles.scoreBadge}>Recurring: {errand.recurrenceRule ?? ''}</span>
      )}
      {ownerName != null && <span className={styles.scoreBadge}>Owner: {ownerName}</span>}
      {trailing}
    </div>
  );
}

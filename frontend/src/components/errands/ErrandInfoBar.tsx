/**
 * Errand info bar — due date, progress (percent + bar + label), and the
 * optional "⚡ Report" link.
 *
 * Shared by the `ErrandDetail` page (with the report link) and the sealed
 * `SealedErrandView` (without it), so the two renderings can't drift. The
 * progress values are page-computed (they differ per kind: tasks vs. quiz).
 */
import styles from './ErrandInfoBar.module.css';
import ReportLink from '../ui/ReportLink';
import { formatLocalDate } from '../../utils/timezone';

export interface ErrandInfoBarProps {
  /** The errand's due date (ISO-8601 API datetime), or null when unset. */
  dueAt: string | null;
  /** 0–100 completion percentage (page-computed from the errand). */
  progressPercent: number;
  /** The human progress label (e.g. "2/5 tasks" or "3/4 questions"). */
  progressLabel: string;
  /** When set, renders the "⚡ Report →" link to the errand's latest report post. */
  reportPostId?: string | null;
}

export default function ErrandInfoBar({
  dueAt,
  progressPercent,
  progressLabel,
  reportPostId,
}: ErrandInfoBarProps) {
  return (
    <div className={styles.infoBar}>
      <div className={styles.dueDate}>
        <strong>Due:</strong> {dueAt ? formatLocalDate(dueAt) : '—'}
      </div>
      <div className={styles.progress}>
        <span>Progress: {progressPercent}%</span>
        <div className={styles.progressBar}>
          <div className={styles.progressFill} style={{ width: `${progressPercent}%` }} />
        </div>
        <span>{progressLabel}</span>
      </div>
      {reportPostId != null && <ReportLink postId={reportPostId}>⚡ Report →</ReportLink>}
    </div>
  );
}

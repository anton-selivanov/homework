/**
 * Presentational occasion detail card.
 *
 * Renders a single occasion's fields (description, location, start/end,
 * color). Pure UI — no data fetching, no routing. The page
 * (`OccasionDetail`) owns the fetch and passes the occasion in.
 */
import type { Occasion } from '../../types';
import { formatLocalDate, formatLocalTime } from '../../utils/timezone';
import MarkdownMediaRenderer from '../markdown/MarkdownMediaRenderer';
import styles from './OccasionCard.module.css';
import EmptyState from '../ui/EmptyState';

interface OccasionCardProps {
  occasion: Occasion | null;
}

export default function OccasionCard({ occasion }: OccasionCardProps) {
  if (!occasion) {
    return <EmptyState icon={'\u{1F4C5}'} message="No occasion selected." />;
  }

  const startDate = formatLocalDate(occasion.startAt);
  const endDate = formatLocalDate(occasion.endAt);
  const startTime = formatLocalTime(occasion.startAt);
  const endTime = formatLocalTime(occasion.endAt);

  return (
    <div className={styles.details}>
      <div className={styles.card}>
        <div className={styles.section}>
          <span className={styles.label}>Description</span>
          {occasion.description ? (
            <div className={styles.value}>
              <MarkdownMediaRenderer content={occasion.description} />
            </div>
          ) : (
            <span className={styles.value}>—</span>
          )}
        </div>
        <div className={styles.section}>
          <span className={styles.label}>Location</span>
          <span className={styles.value}>{occasion.location || '—'}</span>
        </div>
        <div className={styles.section}>
          <span className={styles.label}>Start</span>
          <span className={styles.value}>
            {startDate} at {startTime}
          </span>
        </div>
        <div className={styles.section}>
          <span className={styles.label}>End</span>
          <span className={styles.value}>
            {endDate} at {endTime}
          </span>
        </div>
        {occasion.color && (
          <div className={styles.section}>
            <span className={styles.label}>Color</span>
            <span className={styles.value}>
              <span className={styles.colorDot} style={{ background: occasion.color }} />
            </span>
          </div>
        )}
      </div>
    </div>
  );
}

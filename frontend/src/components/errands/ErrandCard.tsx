/**
 * The errand list card (`/errands`): a `Link` to `/errands/:id` wrapping the
 * shared `ui/CardHeader` (title + subject pill + 🗄️/♻️ archive toggle), the
 * optional progress bar, the description, and the shared `ui/MetaRow` footer
 * (Due · Kind). Presentational — the archive action and the archived dimming
 * come in as props from `useErrandList`.
 */
import { Link } from 'react-router-dom';
import styles from './ErrandCard.module.css';
import CardHeader from '../ui/CardHeader';
import IconButton from '../ui/IconButton';
import MetaRow from '../ui/MetaRow';
import SubjectBadge from '../ui/SubjectBadge';
import type { Errand } from '../../types';
import { formatLocalDate } from '../../utils/timezone';

interface ErrandCardProps {
  errand: Errand;
  /** The subject's own color (from the page's subjects list) for the pill. */
  subjectColor?: string;
  /** True while the list is in "archived" mode — dims the card. */
  archived: boolean;
  canArchive: boolean;
  /** True while this card's archive action is in flight. */
  archiving: boolean;
  onArchive: (errand: Errand) => void;
  onUnarchive: (errand: Errand) => void;
}

export default function ErrandCard({
  errand,
  subjectColor,
  archived,
  canArchive,
  archiving,
  onArchive,
  onUnarchive,
}: ErrandCardProps) {
  const progressPercent = Math.round((errand.progress ?? 0) * 100);
  return (
    <Link
      to={`/errands/${errand.id}`}
      className={`${styles.card} ${archived ? styles.cardArchived : ''}`}
    >
      {/* The header row (title + subject pill + 🗄️/♻️ archive toggle) renders
          through the shared `ui/CardHeader`; the archive toggle is the shared
          `ui/IconButton` — its handler preventDefaults so the button press
          doesn't navigate to the card's errand. */}
      <CardHeader
        title={errand.title}
        titleClassName={styles.cardTitle}
        subject={
          <SubjectBadge
            name={errand.subjectName ?? '—'}
            color={subjectColor}
            className={styles.subjectBadge}
          />
        }
        actions={
          canArchive ? (
            <IconButton
              icon={errand.archivedAt ? '♻️' : '🗄️'}
              label={
                errand.archivedAt
                  ? 'Unarchive'
                  : 'Archive this instance (recurring errands move to their next due date)'
              }
              disabled={archiving}
              onClick={(e) => {
                e.preventDefault();
                e.stopPropagation();
                (errand.archivedAt ? onUnarchive : onArchive)(errand);
              }}
            />
          ) : undefined
        }
      />
      // The progress bar is the legacy detail payload: while the list reads the // 5-table rows
      (step 5.3 slice 5) the value is absent, so the row is hidden // rather than a fake 0% — it
      comes back with the errand detail slice.
      {errand.progress != null && (
        <div className={styles.progressRow}>
          <div className={styles.progressTrack}>
            <div className={styles.progressFill} style={{ width: `${progressPercent}%` }} />
          </div>
          <span className={styles.progressLabel}>{progressPercent}%</span>
        </div>
      )}
      <p className={styles.description}>{errand.description}</p>
      {/* Footer (Due / Kind) — mirrors the PostCard meta row on the posts list:
          a hairline-topped, muted, spaced-out line. */}
      <MetaRow compact spread>
        <span>Due: {errand.dueAt ? formatLocalDate(errand.dueAt.split('T')[0]) : '—'}</span>
        <span>{errand.kind}</span>
      </MetaRow>
    </Link>
  );
}

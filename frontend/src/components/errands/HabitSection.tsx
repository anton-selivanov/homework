/**
 * The HABIT errand section body — streak stats, the "completed today" state,
 * and the "Write proof to complete" CTA.
 *
 * Shared by the `ErrandDetail` page and the sealed `SealedErrandView` (which
 * passes `sealedFor`, adding the sealed note), so the two renderings can't
 * drift. The section wrapper (`<div className="…section">` + `<h2>Habit</h2>`)
 * stays in the host — it's styled by the host's own module.
 */
import styles from './HabitSection.module.css';
import Button from '../ui/Button';
import ReportLink from '../ui/ReportLink';
import MetaRow from '../ui/MetaRow';
import type { ErrandHabit } from '../../types';

export interface HabitSectionProps {
  /** The errand id (builds the "Write proof" deep link). */
  errandId: string;
  /** The running habit state (null when the server hasn't returned one). */
  habit: ErrandHabit | null;
  /** Fallback link target: the errand's latest report post (used when there is no habit proof). */
  reportPostId?: string | null;
  /** When set, renders the sealed notice ("This habit is sealed for …"). */
  sealedFor?: string;
}

export default function HabitSection({
  errandId,
  habit,
  reportPostId,
  sealedFor,
}: HabitSectionProps) {
  return (
    <>
      {habit && (
        <p>
          Streak: {habit.currentStreak ?? 0} day(s) · Best: {habit.longestStreak ?? 0} day(s)
          {habit.lastCompletedAt ? ` · Last: ${habit.lastCompletedAt}` : ''}
        </p>
      )}
      {habit?.doneToday ? (
        <div className={styles.completedWrap}>
          <span className={styles.completedLabel}>✓ Completed today</span>
          {habit.proofPostId != null ? (
            <ReportLink postId={habit.proofPostId}>View proof →</ReportLink>
          ) : reportPostId != null ? (
            <ReportLink postId={reportPostId}>View report →</ReportLink>
          ) : null}
        </div>
      ) : (
        <Button to={`/posts/new?habitErrand=${errandId}`}>Write proof to complete</Button>
      )}
      {sealedFor && (
        <MetaRow>
          This habit is sealed for {sealedFor} — write your proof post to log today's check-in. You
          can't edit the habit settings here.
        </MetaRow>
      )}
    </>
  );
}

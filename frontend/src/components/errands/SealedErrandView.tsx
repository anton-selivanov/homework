/**
 * The read-only "sealed" errand view — what an assignee sees on a shared
 * errand, or an owner previewing that view. Presentational only:
 *
 *   - `ErrandDetail` owns all state (back nav, the subject badge, the 👁
 *     owner-preview toggle + banner, the progress values, and the SIMPLE
 *     task actions) and hands those in as `ReactNode` slots / callbacks;
 *   - this component renders the fixed structure (badges, info bar, and the
 *     per-kind sections) plus those slots, so the page stays a thin controller.
 *
 * It reuses the same shared building blocks as the editor path —
 * `ErrandMetaBadges` (the meta badge row), `ErrandTaskList` (sealed mode),
 * `QuizSection` (sealed), `ErrandInfoBar`, and `HabitSection` (with the sealed
 * note) — so the sealed markup and the editor's read-only sections can't drift.
 */
import type { CSSProperties, ReactNode } from 'react';
import styles from './SealedErrandView.module.css';
import type { Errand } from '../../types';
import type { UseErrandTasksReturn } from '../../hooks/errands/useErrandTasks';
import PageHeader from '../ui/PageHeader';
import CopyLinkButton from '../ui/CopyLinkButton';
import ReportLink from '../ui/ReportLink';
import MetaRow from '../ui/MetaRow';
import InlineBanner from '../ui/InlineBanner';
import MarkdownMediaRenderer from '../markdown/MarkdownMediaRenderer';
import ErrandInfoBar from './ErrandInfoBar';
import ErrandMetaBadges from './ErrandMetaBadges';
import ErrandSection from './ErrandSection';
import ErrandTaskList from './ErrandTaskList';
import HabitSection from './HabitSection';
import QuizSection from '../quiz/QuizSection';

interface SealedErrandViewProps {
  errand: Errand;
  /** "you" (the real assignee) or the assignee's name (owner preview). */
  sealedFor: string;
  /** The back-button action (the page's `navigate(...)` / `goBack`). */
  onBack: () => void;
  /** Accessible name for the back button. */
  backLabel: string;
  /** The subject badge (page-computed from the loaded subject color). */
  subjectBadge: ReactNode;
  /** The 👁 owner-preview toggle (page-computed; `null` when not previewable). */
  previewToggle: ReactNode;
  /** The owner-preview banner (page-computed; `null` unless previewing). */
  previewBanner: ReactNode;
  /** Progress-bar percent (0–100; computed by the page's controller). */
  progressPercent: number;
  /** Progress label ("1/2 tasks" or "3/4 questions"). */
  progressLabel: string;
  /** The `useErrandTasks` slice (SIMPLE: ticking a task off stays allowed in the sealed view). */
  tasks: UseErrandTasksReturn;
  /** Called after an inline quiz submit (the page refetches progress / scores). */
  onQuizSubmitted?: () => void;
  /** The shared page-width style (from `usePageLayout`) so this view matches the width of the other pages. */
  layoutStyle?: CSSProperties;
  /** The layout-columns select (page-owned), rendered after the copy-link. */
  layoutControl?: ReactNode;
}

export default function SealedErrandView({
  errand,
  sealedFor,
  onBack,
  backLabel,
  subjectBadge,
  previewToggle,
  previewBanner,
  progressPercent,
  progressLabel,
  tasks,
  onQuizSubmitted,
  layoutStyle,
  layoutControl,
}: SealedErrandViewProps) {
  return (
    <div className={styles.container} style={layoutStyle}>
      <PageHeader
        layout="detail"
        onBack={onBack}
        backAriaLabel={backLabel}
        leadingSlot={layoutControl}
        title={errand.title}
      >
        {previewToggle}
        <CopyLinkButton path={`/errands/${errand.id}`} />
      </PageHeader>
      <div className={styles.header}>
        {previewBanner}
        {/* The meta badge row (subject / assignee / kind / recurring / owner) is
            owned by the shared `ErrandMetaBadges` so the sealed view and the
            `ErrandDetail` view mode render the same row and can't drift. The
            sealed-only bits — the `Owner` pill and the "⚑ Report" link — are
            passed in as `ownerName` / `trailing`. */}
        <ErrandMetaBadges
          errand={errand}
          subject={subjectBadge}
          ownerName={errand.ownerName ?? '—'}
          trailing={
            errand.reportPostId != null ? (
              <ReportLink
                postId={errand.reportPostId}
                title="Open the latest auto-generated report for this errand"
              >
                ⚑ Report
              </ReportLink>
            ) : null
          }
        />
        <ErrandInfoBar
          dueAt={errand.dueAt ?? null}
          progressPercent={progressPercent}
          progressLabel={progressLabel}
        />
        {errand.description ? (
          <div className={styles.markdown}>
            <MarkdownMediaRenderer content={errand.description} />
          </div>
        ) : null}
      </div>

      <div className={styles.content}>
        {errand.kind === 'SIMPLE' && (
          <ErrandSection title="Tasks">
            {tasks.taskError && (
              <InlineBanner
                tone="error"
                message={tasks.taskError}
                onDismiss={tasks.dismissTaskError}
              />
            )}
            <ErrandTaskList
              tasks={errand.tasks}
              checkboxEnabled
              manageable={false}
              onToggle={(task) => void tasks.toggleTask(task)}
              emptyMessage="No tasks to complete."
              note={`This checklist is sealed for ${sealedFor} — tick off the tasks as
                you finish them, but you can't add, remove, or edit them here.`}
            />
          </ErrandSection>
        )}

        {errand.kind === 'QUIZ' && (
          // No `title` — `QuizSection` renders its own unified `Quiz: …` header
          // row (name + stats + actions on one line) as the card's heading.
          <ErrandSection>
            <QuizSection
              errandId={errand.id}
              initialQuiz={errand.quiz ?? null}
              errandSubjectId={errand.subjectId ?? null}
              sealed
              onSubmitted={onQuizSubmitted}
            />
            <MetaRow>
              This quiz is sealed for {sealedFor} — take it (or retake it) as many times as you
              like, but you can't edit it here.
            </MetaRow>
          </ErrandSection>
        )}

        {errand.kind === 'HABIT' && (
          <ErrandSection title="Habit">
            <HabitSection
              errandId={errand.id}
              habit={errand.habit ?? null}
              reportPostId={errand.reportPostId ?? null}
              sealedFor={sealedFor}
            />
          </ErrandSection>
        )}
      </div>
    </div>
  );
}

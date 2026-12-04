/**
 * Link a quiz to a QUIZ errand (and re-point it later). Rendered inside
 * the errand detail page when `kind === 'QUIZ'`. Shows the currently linked
 * quiz, the submission summary, the shared take form (answer inline), and —
 * in edit mode — the quiz picker + link/re-link action.
 *
 * The first row is the section's unified header — `Quiz: <name>` followed by
 * the question/submission stats and the 🧩/✏️/⤢/🚀 actions, all on one line.
 * It replaces the old separate `Quiz` card title (so `ErrandSection` is used
 * here with no `title`) and the old `Linked quiz:` label.
 *
 * Taking inline is the default — the full `QuizTakeForm` sits right here, so
 * the quiz is answered without leaving the errand; its question cards follow
 * the user's shared layout column count (`usePageLayout`, like the take page). The quiz row's 🚀 icon
 * button submits it (like the errand page's 💾 save, and the take page's
 * header button); the ⤢ fullscreen icon button opens the dedicated full-page take
 * view (`/quiz/take/:id`) for those who want the questions bigger, without
 * the errand's other details.
 *
 * The quiz picker / link form is shown only when `canLink` (the errand's edit
 * mode) and not `sealed` — sealed to the assignee, and out of scope in plain
 * view mode. See `domain/permissions.isSealedErrandAssignee`.
 *
 * Presentational only: the quiz fetch + link/re-link action live in
 * `useQuizLink`, the take flow in `useTakeQuiz` (via `QuizTakeForm`).
 * Errors and success use the shared `InlineBanner`,
 * and the actions use the shared `IconButton` / `Button`.
 */
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import styles from './QuizSection.module.css';
import type { ErrandQuiz } from '../../types';
import { useQuizLink } from '../../hooks/quiz/useQuizLink';
import { useTakeQuiz } from '../../hooks/quiz/useTakeQuiz';
import { usePageLayout } from '../../hooks/core/usePageLayout';
import InlineBanner from '../ui/InlineBanner';
import IconButton from '../ui/IconButton';
import QuizTakeForm from './QuizTakeForm';
import Button from '../ui/Button';

interface QuizSectionProps {
  errandId: string;
  /** The quiz summary currently attached to the errand (may be null). */
  initialQuiz: ErrandQuiz | null | undefined;
  /**
   * The errand's subject. The quiz picker is limited to quizzes in this subject
   * (the backend rejects any cross-subject link), so a different-subject quiz can't
   * even be selected.
   */
  errandSubjectId?: string | null;
  /** Called after a successful link so the parent can refresh the errand. */
  onLinked?: () => void;
  /**
   * Called after a successful inline quiz submit so the parent can refresh the
   * errand (submission count / last score / progress update).
   */
  onSubmitted?: () => void;
  /**
   * Whether the quiz picker / link-re-link form is available — the errand's
   * edit mode. View mode (and the sealed assignee view) show the quiz summary
   * + take form only.
   */
  canLink?: boolean;
  /**
   * When true the viewer is the sealed assignee: show the linked quiz + take
   * form / Fullscreen only, and hide the quiz picker / link form (the quiz is
   * sealed to them — they can take it, not edit it).
   */
  sealed?: boolean;
}

export default function QuizSection({
  errandId,
  initialQuiz,
  errandSubjectId,
  onLinked,
  onSubmitted,
  canLink = true,
  sealed = false,
}: QuizSectionProps) {
  // Quiz fetch + link/re-link live in `useQuizLink`; the picker is fetched only
  // when the viewer may link (edit mode — and never for the sealed assignee).
  const quizLink = useQuizLink(errandId, {
    enabled: !sealed && canLink,
    subjectId: errandSubjectId,
    initialQuizId: initialQuiz?.quizId,
    onLinked,
  });
  // The take slice this section owns; the questions load only while a quiz is
  // linked (no quiz → nothing to take, and no 404 fetch).
  const take = useTakeQuiz(errandId, { enabled: !!initialQuiz });
  // Shared layout preference (Settings) — the inline question cards render in
  // the user's column count, same as the full take page.
  const layout = usePageLayout();
  const navigate = useNavigate();
  // Confirmation after the 🚀 submit; the next successful submit re-shows it.
  const [justSubmitted, setJustSubmitted] = useState(false);

  const submissionCount = initialQuiz?.submissionCount;
  const lastScore = initialQuiz?.lastSubmission
    ? Math.round(initialQuiz.lastSubmission.score * 100)
    : null;
  // "Retake" once they've submitted at least once; "Take" on the first attempt.
  const retake = (submissionCount ?? 0) > 0;

  // Submit from the quiz-row 🚀 button: score, reset for a retake, refresh.
  const handleSubmit = async () => {
    if (!take.canSubmit || take.submitting) return;
    const ok = await take.submit();
    if (ok) {
      take.resetAnswers();
      setJustSubmitted(true);
      onSubmitted?.();
    }
  };

  return (
    <div className={styles.wrap}>
      {initialQuiz ? (
        <>
          <div className={styles.current}>
            {/* Unified header: the section title (`Quiz:`) + the linked quiz
                name + the question/submission stats + the actions, all on one
                line — this row is the card's heading. */}
            <span>
              <strong>Quiz:</strong> {initialQuiz.quizTitle ?? `#${initialQuiz.quizId}`}
            </span>
            {typeof initialQuiz.questionCount === 'number' && (
              <span className={styles.count}>
                {initialQuiz.questionCount} question{initialQuiz.questionCount === 1 ? '' : 's'}
              </span>
            )}
            {typeof submissionCount === 'number' && (
              <span className={styles.count}>
                {submissionCount} submission{submissionCount === 1 ? '' : 's'}
                {lastScore != null ? ` — last score ${lastScore}%` : ''}
              </span>
            )}
            <div className={styles.actionsEnd}>
              {!sealed && (
                <>
                  <IconButton icon="🧩" label="Manage quizzes" onClick={() => navigate('/quiz')} />
                  <IconButton
                    icon="✏️"
                    label="Edit this quiz"
                    onClick={() => navigate(`/quiz/${initialQuiz.quizId}`)}
                  />
                </>
              )}
              <IconButton
                icon={<span className={styles.fsIcon}>⤢</span>}
                label={retake ? 'Retake fullscreen' : 'Take fullscreen'}
                onClick={() => navigate(`/quiz/take/${errandId}`)}
              />
              {/* 🚀 Submit inline — the same icon button as the take page's header. */}
              <IconButton
                icon="🚀"
                label="Submit answers"
                disabled={!take.canSubmit || take.submitting}
                onClick={() => void handleSubmit()}
              />
            </div>
          </div>

          {/* The quiz is answered right here, by default; the full page above is
              the optional bigger view. */}
          {justSubmitted && (
            <InlineBanner
              tone="success"
              message="Quiz submitted — the score is recorded. Retake it any time."
            />
          )}

          <QuizTakeForm take={take} columns={layout.columns} />
        </>
      ) : (
        <div className={styles.emptyRow}>
          <strong>Quiz:</strong>
          <p className={styles.none}>No quiz linked yet.</p>
          {!sealed && (
            <IconButton icon="🧩" label="Manage quizzes" onClick={() => navigate('/quiz')} />
          )}
        </div>
      )}

      {!sealed && canLink && (
        <>
          {quizLink.linkError && (
            <InlineBanner
              tone="error"
              message={quizLink.linkError}
              onDismiss={quizLink.clearLinkError}
            />
          )}
          {quizLink.justLinked && <InlineBanner tone="success" message="Quiz linked." />}

          {quizLink.quizzes.length === 0 && (
            <p className={styles.none}>No matching quizzes available yet.</p>
          )}

          <form
            className={styles.form}
            onSubmit={(e) => {
              e.preventDefault();
              void quizLink.link();
            }}
          >
            <select
              className={styles.select}
              value={quizLink.quizId}
              onChange={(e) => quizLink.setQuizId(e.target.value)}
              aria-label="Select a quiz"
            >
              <option value="">Select a quiz…</option>
              {quizLink.quizzes.map((q) => (
                <option key={q.id} value={q.id}>
                  {q.title} ({q.questionCount ?? 0})
                </option>
              ))}
            </select>
            <Button
              type="submit"
              loading={quizLink.linking}
              loadingLabel="Linking…"
              disabled={quizLink.quizId === ''}
            >
              {initialQuiz ? 'Re-link quiz' : 'Link quiz'}
            </Button>
          </form>
        </>
      )}
    </div>
  );
}

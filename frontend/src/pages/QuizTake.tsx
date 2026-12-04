/**
 * The dedicated full-page "Take a quiz" view (`/quiz/take/:errandId`): the
 * quiz's questions on their own, bigger and without the errand's other
 * details.
 *
 * Thin page over the shared building blocks: the answer form is
 * `quiz/QuizTakeForm` (also embedded inline on the errand page via
 * `QuizSection`), driven by the `useTakeQuiz` slice this page owns. The page
 * adds the chrome: back nav, the heading, the shared layout-columns select
 * (the question cards render in that many masonry columns), and the submit
 * action as an icon button in the header row (🚀 / ⏳, like the errand page's
 * 💾 save — the form's footer button is hidden here).
 */
import { useNavigate, useParams } from 'react-router-dom';
import styles from './QuizTake.module.css';
import QuizTakeForm from '../components/quiz/QuizTakeForm';
import IconButton from '../components/ui/IconButton';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import PageHeader from '../components/ui/PageHeader';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useTakeQuiz } from '../hooks/quiz/useTakeQuiz';

export default function QuizTake() {
  const { errandId: errandIdParam } = useParams<{ errandId: string }>();
  const errandId = errandIdParam ?? '';
  const navigate = useNavigate();
  const backTo = `/errands/${errandId}`;

  // Shared layout preference — the page width follows the user's chosen column
  // count, and the question cards render in that many masonry columns.
  const layout = usePageLayout();
  const take = useTakeQuiz(errandId);

  // Submit from the header icon button: score, reset for a retake, return.
  const handleSubmit = async () => {
    if (!take.canSubmit || take.submitting) return;
    const ok = await take.submit();
    if (ok) {
      take.resetAnswers();
      navigate(backTo);
    }
  };

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title="Take this quiz"
        layout="center"
        onBack={() => navigate(backTo)}
        backAriaLabel="Back to errand"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
      >
        <IconButton
          icon={take.submitting ? '⏳' : '🚀'}
          label={take.submitting ? 'Submitting…' : 'Submit answers'}
          onClick={handleSubmit}
          disabled={!take.canSubmit || take.submitting}
        />
      </PageHeader>

      <QuizTakeForm take={take} columns={layout.columns} />
    </div>
  );
}

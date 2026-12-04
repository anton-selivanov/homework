/**
 * /quiz/new — create a quiz (title + subject; both required).
 *
 * Thin presentational page: the form state + save flow live in
 * `useQuizNew`. Editing an existing quiz's title/subject is done inline
 * on the quiz's detail page (`QuizDetail`). Saving navigates to the new
 * quiz's detail page.
 *
 * The actions live in the header row (the app's convention — `EditOccasion`,
 * `PostDetail`): ↩️ Cancel (back to the quiz list) and 💾 Create (runs the
 * form's save flow), so the card below holds only the fields.
 */
import { useNavigate } from 'react-router-dom';
import styles from './QuizNew.module.css';
import { useQuizNew } from '../hooks/quiz/useQuizNew';
import QuizFormFields from '../components/quiz/QuizFormFields';
import InlineBanner from '../components/ui/InlineBanner';
import IconButton from '../components/ui/IconButton';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import PageHeader from '../components/ui/PageHeader';
import { usePageLayout } from '../hooks/core/usePageLayout';

export default function QuizNew() {
  const navigate = useNavigate();
  const form = useQuizNew((quizId) => navigate(`/quiz/${quizId}`));
  // Shared layout preference — the page width follows the user's chosen column
  // count, so this page reads at the same width as the list pages.
  const layout = usePageLayout();

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title="Create quiz"
        layout="center"
        onBack={() => navigate('/quiz')}
        backAriaLabel="Back to quizzes"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
      >
        <IconButton icon="↩️" label="Cancel" onClick={() => navigate('/quiz')} />
        <IconButton
          icon="💾"
          label="Create"
          onClick={() => form.handleSave()}
          disabled={!form.canSave || form.saving}
        />
      </PageHeader>

      <form className={styles.form} onSubmit={form.handleSave} noValidate>
        <QuizFormFields
          isCreate
          subjects={form.subjects}
          title={form.title}
          setTitle={form.setTitle}
          subjectId={form.subjectId}
          setSubjectId={form.setSubjectId}
          columns={layout.columns}
        />

        {form.saveError && (
          <InlineBanner tone="error" message={form.saveError} onDismiss={form.clearErrors} />
        )}
      </form>
    </div>
  );
}

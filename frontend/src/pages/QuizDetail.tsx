/**
 * /quiz/:id — view a quiz and its questions, and edit the quiz's title/subject.
 *
 * Thin presentational page: loading, the inline "Edit quiz" form, and the
 * delete-question flow all live in `useQuizDetail`.
 */
import { useNavigate, useParams } from 'react-router-dom';
import styles from './QuizDetail.module.css';
import { useQuizDetail } from '../hooks/quiz/useQuizDetail';
import QuizFormFields from '../components/quiz/QuizFormFields';
import QuestionList from '../components/quiz/QuestionList';
import ResourceState from '../components/ui/ResourceState';
import EmptyState from '../components/ui/EmptyState';
import InlineBanner from '../components/ui/InlineBanner';
import DeleteConfirm from '../components/ui/DeleteConfirm';
import CreateButton from '../components/ui/CreateButton';
import PageHeader from '../components/ui/PageHeader';
import IconButton from '../components/ui/IconButton';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import SeederToggleButton from '../components/ui/SeederToggleButton';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useSeederToggle } from '../hooks/seeders/useSeederToggle';
import { detailSplitColumns } from '../utils/layout';

export default function QuizDetail() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const quizId = id ?? '';
  const detail = useQuizDetail(quizId);
  // Shared layout preference — the page width follows the user's chosen column
  // count, so this page reads at the same width as the list pages.
  const layout = usePageLayout();
  // Admin 🌱 seeder toggle (ADMIN + active seeder only): add / remove this quiz (question
  // bank) to / from the active seeder (capturing its questions).
  const seederToggle = useSeederToggle('quiz');

  const {
    quiz,
    questions,
    loading,
    loadError,
    refetch,
    subjects,
    title,
    setTitle,
    subjectId,
    setSubjectId,
    saving,
    saveError,
    clearErrors,
    canSave,
    handleSave,
    handleRevert,
    deleteTarget,
    setDeleteTarget,
    deleteError,
    dismissDeleteError,
    handleConfirmDelete,
  } = detail;

  // Back leaves the page AND discards any unsaved quiz edits (the old "Revert"
  // button's job). `handleRevert` re-applies the saved values; navigating then
  // unmounts the form, so the edits are gone either way.
  const handleBack = () => {
    handleRevert();
    navigate('/quiz');
  };

  return (
    <div className={styles.container} style={layout.style}>
      {/* One shared top bar (back + layout selector · title · actions) — the same
          `PageHeader` (`layout="detail"`) PostDetail and OccasionDetail use, so
          the four detail pages' chrome can't drift. Actions render only once the
          quiz loads. */}
      <PageHeader
        layout="detail"
        onBack={handleBack}
        backAriaLabel="Back to quizzes (discards unsaved changes)"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
        title={quiz ? quiz.title : 'Quiz'}
      >
        {quiz && (
          <>
            <IconButton icon="💾" label="Save" onClick={handleSave} disabled={!canSave || saving} />
            {/* "Add a question" as a quiet icon action: the 💡 bulb glyph (a
                non-red "question" icon) + the standard blue "+" badge, like
                +Post / +Quiz. */}
            <CreateButton
              icon={'\u{1F4A1}'}
              label="Add a question"
              onClick={() => navigate(`/quiz/${quiz.id}/question/new`)}
            />
            {seederToggle.canToggle && (
              <SeederToggleButton
                isMember={seederToggle.isMember(quiz.title)}
                onToggle={() => void seederToggle.toggle(String(quiz.id), quiz.title)}
                seederName={seederToggle.seederName}
                disabled={seederToggle.busy}
              />
            )}
          </>
        )}
      </PageHeader>

      {loading || loadError ? (
        <ResourceState
          loading={loading}
          error={loadError}
          onRetry={refetch}
          errorFallback="Failed to load quiz"
        />
      ) : !quiz ? (
        <EmptyState
          variant="notFound"
          message="That quiz was not found. It may have been deleted."
        />
      ) : (
        <>
          {/* Badge + "Edit quiz" panel first, then the question list — the order
              of the 1-column stack. At 2+ columns `splitActive` pins the tracks
              back to fluid main + 360px side (`detailSplitColumns`). */}
          <div
            className={`${styles.split} ${layout.columns > 1 ? styles.splitActive : ''}`}
            style={{ gridTemplateColumns: detailSplitColumns(layout.columns) }}
          >
            <div className={styles.side}>
              <div className={styles.badges}>
                <span className={styles.badge}>{quiz.subjectName}</span>
              </div>
              <div className={styles.editorCard}>
                <h2 className={styles.editorTitle}>Edit quiz</h2>
                <form className={styles.editorForm} onSubmit={handleSave} noValidate>
                  {/* The edit card sits in the fixed 360px side track — a single
                      column of context, so the fields stack one per row even when
                      the page layout is 2–4 columns. */}
                  <QuizFormFields
                    subjects={subjects}
                    title={title}
                    setTitle={setTitle}
                    subjectId={subjectId}
                    setSubjectId={setSubjectId}
                    columns={1}
                  />
                </form>
              </div>
              {saveError && (
                <InlineBanner tone="error" message={saveError} onDismiss={clearErrors} />
              )}
            </div>

            <div className={styles.main}>
              {deleteError && (
                <InlineBanner tone="error" message={deleteError} onDismiss={dismissDeleteError} />
              )}
              <QuestionList
                questions={questions}
                onEdit={(q) => navigate(`/quiz/${quiz.id}/question/${q.id}/edit`)}
                onDelete={setDeleteTarget}
              />
            </div>
          </div>

          {deleteTarget && (
            <DeleteConfirm
              entity="Question"
              message={`Delete this question: "${deleteTarget.prompt}"?`}
              onConfirm={handleConfirmDelete}
              onCancel={() => setDeleteTarget(null)}
            />
          )}
        </>
      )}
    </div>
  );
}

/**
 * /quiz — manage quizzes (question banks).
 *
 * Thin presentational page: loading + the delete flow live in
 * `useQuizList`. Creating a quiz navigates to `/quiz/new`; a quiz's
 * questions and title/subject are managed on its detail page (`/quiz/:id`).
 */
import { Link, useNavigate } from 'react-router-dom';
import styles from './QuizList.module.css';
import EmptyState from '../components/ui/EmptyState';
import { useQuizList } from '../hooks/quiz/useQuizList';
import { usePageLayout } from '../hooks/core/usePageLayout';
import SubjectBadge from '../components/ui/SubjectBadge';
import ResourceState from '../components/ui/ResourceState';
import InlineBanner from '../components/ui/InlineBanner';
import CardGrid from '../components/ui/CardGrid';
import MoreMenu from '../components/ui/MoreMenu';
import CardHeader from '../components/ui/CardHeader';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import DeleteConfirm from '../components/ui/DeleteConfirm';
import PageHeader from '../components/ui/PageHeader';
import CreateButton from '../components/ui/CreateButton';

export default function QuizList() {
  const navigate = useNavigate();
  const {
    quizzes,
    loading,
    loadError,
    refetch,
    deleteTarget,
    setDeleteTarget,
    deleteError,
    dismissDeleteError,
    handleConfirmDelete,
    subjects,
  } = useQuizList();
  // The shared layout preference (Settings → layout columns): the column count
  // the list renders at, the page max-width it implies, and the setter wired
  // to the header's 1–4 select (persisted to settings by the hook itself).
  const layout = usePageLayout();

  const questionLabel = (n: number) => `${n} question${n === 1 ? '' : 's'}`;

  // The card list — rendered the same way in both layout modes, so the two
  // branches below only differ in the wrapper (masonry vs. single column).
  const quizCards = quizzes.map((quiz) => {
    const n = quiz.questionCount ?? 0;
    // Subject badge — the subject's own color as the background (from
    // the subjects list the hook loads), white/ink text for contrast;
    // falls back to the CSS default blue when it has no color.
    const subjectColor = subjects.find((s) => s.id === quiz.subjectId)?.color;
    return (
      <div key={quiz.id} className={`ui-card ${styles.card}`}>
        <Link to={`/quiz/${quiz.id}`} className={styles.cardLink}>
          {/* The header row (title + subject pill) renders through the shared
              `ui/CardHeader` — the row look lives in
              ui/CardHeader.module.css; this module keeps the subject pill
              (.badge). */}
          <CardHeader
            title={quiz.title}
            subject={
              <SubjectBadge name={quiz.subjectName} color={subjectColor} className={styles.badge} />
            }
          />
          <p className={styles.count}>{questionLabel(n)}</p>
        </Link>
        <div className={styles.cardActions}>
          {/* Edit/Delete live behind a quiet "⋯" menu so the list reads as
              content first (the same treatment as the post list cards). */}
          <MoreMenu
            label={quiz.title}
            items={[
              { icon: '✏️', label: 'Edit', onClick: () => navigate(`/quiz/${quiz.id}`) },
              {
                icon: '🗑️',
                label: 'Delete',
                onClick: () => setDeleteTarget(quiz),
                destructive: true,
              },
            ]}
          />
        </div>
      </div>
    );
  });

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title="Quizzes"
        layout="spread"
        onBack={() => navigate('/errands')}
        backAriaLabel="Back to Errands"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
      >
        <CreateButton icon={'\u{1F9E9}'} label="New quiz" onClick={() => navigate('/quiz/new')} />
      </PageHeader>

      {(loading || loadError) && (
        <ResourceState
          loading={loading}
          error={loadError}
          onRetry={refetch}
          errorFallback="Failed to load quizzes"
        />
      )}

      {deleteError && (
        <InlineBanner tone="error" message={deleteError} onDismiss={dismissDeleteError} />
      )}

      {!loading && (
        <div className={styles.list}>
          <CardGrid
            columns={layout.columns}
            gap={16}
            empty={
              quizzes.length === 0 && (
                <EmptyState
                  icon={'\u{1F9E9}'}
                  message="No quizzes yet — create one using the button above."
                />
              )
            }
          >
            {quizCards}
          </CardGrid>
        </div>
      )}

      {deleteTarget && (
        <DeleteConfirm
          entity="Quiz"
          message={`Delete quiz "${deleteTarget.title}" and its ${
            deleteTarget.questionCount ?? 0
          } ${deleteTarget.questionCount === 1 ? 'question' : 'questions'}?`}
          onConfirm={handleConfirmDelete}
          onCancel={() => setDeleteTarget(null)}
        />
      )}
    </div>
  );
}

/**
 * Create / edit a single question inside a quiz.
 *
 * One component, two routes:
 *   - `/quiz/:quizId/question/new`         → create mode (no `:qid` param)
 *   - `/quiz/:quizId/question/:qid/edit`   → edit mode (has `:qid` param)
 *
 * Thin presentational page: loading, form state, validation and save all live
 * in `useQuizQuestionEdit`. Saving navigates back to the quiz's detail page.
 */
import { useNavigate, useParams } from 'react-router-dom';
import type { QuizQuestionType, ScorerStrategy } from '../types';
import styles from './QuizQuestionEdit.module.css';
import { useQuizQuestionEdit } from '../hooks/quiz/useQuizQuestionEdit';
import ResourceState from '../components/ui/ResourceState';
import EmptyState from '../components/ui/EmptyState';
import InlineBanner from '../components/ui/InlineBanner';
import IconButton from '../components/ui/IconButton';
import QuestionOptionEditor from '../components/quiz/QuestionOptionEditor';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import PageHeader from '../components/ui/PageHeader';
import SelectField from '../components/ui/SelectField';
import TextAreaField from '../components/ui/TextAreaField';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { fieldGridColumns } from '../utils/layout';

export default function QuizQuestionEdit() {
  const { quizId: quizIdParam, qid } = useParams<{ quizId: string; qid?: string }>();
  const navigate = useNavigate();
  const quizId = quizIdParam ?? '';
  const isNew = qid === undefined;
  const questionId = isNew ? undefined : qid;
  const backTo = `/quiz/${quizId}`;

  const form = useQuizQuestionEdit({
    quizId,
    isNew,
    questionId,
    onSaved: () => navigate(backTo),
  });
  // Shared layout preference — the page width follows the user's chosen column
  // count, so this page reads at the same width as the list pages.
  const layout = usePageLayout();

  // Back = leave and undo: discard unsaved edits before navigating back to the quiz.
  const handleBack = () => {
    form.reset();
    navigate(backTo);
  };

  const saveLabel = isNew ? 'Create question' : 'Save';

  // The shared page header (back + 1–4 layout selector on the left, the title
  // centred) — the one top bar every list/edit page uses. The 💾 save sits in the
  // right-hand actions slot, shown only once the form is ready.
  const headerProps = {
    title: isNew ? 'New question' : 'Edit question',
    layout: 'center' as const,
    onBack: handleBack,
    backAriaLabel: 'Back to quiz (discards unsaved changes)',
    leadingSlot: <LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />,
  };

  if (form.loading || form.loadError) {
    return (
      <div className={styles.container} style={layout.style}>
        <PageHeader {...headerProps} />
        <ResourceState
          loading={form.loading}
          error={form.loadError}
          errorFallback="Failed to load question"
        />
      </div>
    );
  }

  if (form.notFound) {
    return (
      <div className={styles.container} style={layout.style}>
        <PageHeader {...headerProps} />
        <EmptyState
          variant="notFound"
          message="That question was not found. It may have been deleted."
        />
      </div>
    );
  }

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader {...headerProps}>
        <IconButton
          icon="💾"
          label={saveLabel}
          onClick={() => form.handleSave()}
          disabled={!form.canSave}
        />
      </PageHeader>

      <form className={styles.form} onSubmit={form.handleSave} noValidate>
        <TextAreaField
          id="q-prompt"
          label="Prompt"
          value={form.prompt}
          onChange={form.setPrompt}
          placeholder="What is being asked?"
          rows={2}
        />

        {/* Type / Scoring share a 2-track grid when the layout is 2+ columns
            (single stacked row at 1, via `fieldGridColumns`). */}
        <div
          className={styles.fieldGrid}
          style={{ gridTemplateColumns: fieldGridColumns(layout.columns, 2) }}
        >
          <SelectField
            id="q-type"
            label="Type"
            value={form.type}
            onChange={(v) => form.setType(v as QuizQuestionType)}
            options={[
              { value: 'CHOICE', label: 'Multiple choice (CHOICE)' },
              { value: 'TEXT', label: 'Free text (TEXT)' },
              { value: 'ORDER', label: 'Ordering (ORDER)' },
              { value: 'MATCH', label: 'Match two sets (MATCH)' },
              { value: 'SORT', label: 'Sort cards into areas (SORT)' },
            ]}
          />

          <SelectField
            id="q-strategy"
            label="Scoring"
            value={form.scorerStrategy}
            onChange={(v) => form.setScorerStrategy(v as ScorerStrategy)}
            options={
              form.type === 'ORDER' || form.type === 'SORT'
                ? [
                    {
                      value: 'PARTIAL_CREDIT',
                      label: 'Partial credit — correct positions + transitions',
                    },
                    {
                      value: 'ALL_OR_NOTHING',
                      label: 'All-or-nothing — full score only on the exact order',
                    },
                  ]
                : [
                    {
                      value: 'PARTIAL_CREDIT',
                      label: 'Partial credit — sum matched weights (cap at 1.0)',
                    },
                    { value: 'BEST_PICK', label: 'Best pick — highest matched weight' },
                    {
                      value: 'ALL_OR_NOTHING',
                      label: 'All-or-nothing — full score only on a complete match',
                    },
                  ]
            }
          />
        </div>

        {/* The options / items / pairs field (per question type) — extracted
            to `components/quiz/QuestionOptionEditor` so the five mutually-
            exclusive editors don't inline here; it is presentational over the
            same `form` slice this page owns. */}
        <QuestionOptionEditor form={form} />

        {form.saveError && (
          <InlineBanner tone="error" message={form.saveError} onDismiss={form.clearErrors} />
        )}
      </form>
    </div>
  );
}

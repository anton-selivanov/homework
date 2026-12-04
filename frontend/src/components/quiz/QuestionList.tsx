/**
 * Presentational list of a quiz's questions, shown on the quiz detail page
 * (`QuizDetail`). Each row shows the type badge, the scoring strategy, the
 * prompt, and (for CHOICE questions) the scored options, plus edit / delete
 * actions.
 *
 * Pure UI — the page (`useQuizDetail`) owns the fetch and the edit/delete
 * navigation; this component just receives the questions and two callbacks, so
 * it can be unit-tested in isolation. Edit / Delete live behind the shared
 * `ui/MoreMenu` ⋯ menu (the same treatment as the post / quiz list cards).
 */
import styles from './QuestionList.module.css';
import EmptyState from '../ui/EmptyState';
import SectionHeader from '../ui/SectionHeader';
import MoreMenu from '../ui/MoreMenu';
import type { Question } from '../../types';

interface QuestionListProps {
  questions: Question[];
  /** Open a question in the editor (the page navigates to `/quiz/:quizId/question/:qid/edit`). */
  onEdit: (q: Question) => void;
  /** Ask the page to delete a question (the page drives the `ConfirmDialog`). */
  onDelete: (q: Question) => void;
}

export default function QuestionList({ questions, onEdit, onDelete }: QuestionListProps) {
  return (
    <section className={styles.section}>
      {/* The shared section heading (title + "(N)" count badge). */}
      <SectionHeader title="Questions" count={questions.length} />
      {questions.length === 0 && (
        <EmptyState
          icon={'\u2753'}
          message={
            'No questions yet — use the "Add a question" button in the header to add the first one.'
          }
        />
      )}
      <ul className={styles.questionList}>
        {questions.map((q) => (
          <li key={q.id} className={styles.question}>
            <div className={styles.questionBody}>
              <span className={styles.typeBadge}>{q.type}</span>
              <span className={styles.strategyBadge}>{q.scorerStrategy.replace(/_/g, ' ')}</span>
              <p className={styles.questionPrompt}>{q.prompt}</p>
              {(q.type === 'MATCH' || q.type === 'SORT') && q.matchPairs?.length ? (
                <ul className={styles.options}>
                  {q.matchPairs.map((pr, i) => (
                    <li key={'mp' + i} className={styles.option}>
                      {pr.left} → {pr.right}
                    </li>
                  ))}
                </ul>
              ) : q.type === 'ORDER' && q.options?.length ? (
                <p className={styles.orderSequence}>
                  {q.options.map((o, i) => `${i + 1}. ${o.text}`).join(' \u2192 ')}
                </p>
              ) : q.options?.length ? (
                <ul className={styles.options}>
                  {q.options.map((o, i) => (
                    <li key={`${i}-${o.text}`} className={styles.option}>
                      {o.text}
                      <span className={styles.optionScore}>{o.score.toFixed(2)}</span>
                    </li>
                  ))}
                </ul>
              ) : null}
            </div>
            <div className={styles.questionActions}>
              {/* Edit/Delete live behind a quiet "⋯" menu (the same treatment
                  as the post / quiz list cards); Delete is flagged destructive. */}
              <MoreMenu
                label={`Question: ${q.prompt}`}
                items={[
                  { icon: '✏️', label: 'Edit', onClick: () => onEdit(q) },
                  { icon: '🗑️', label: 'Delete', onClick: () => onDelete(q), destructive: true },
                ]}
              />
            </div>
          </li>
        ))}
      </ul>
    </section>
  );
}

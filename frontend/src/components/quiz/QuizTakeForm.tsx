/**
 * QuizTakeForm — the shared "answer the quiz" form: the errand's linked
 * questions (sanitized — no answer key) with per-question answers, and the
 * submit action for server-side scoring.
 *
 * Hosted in two places, which is why it is its own component:
 *   - inline on the errand page (via `QuizSection`);
 *   - the dedicated full-page take view (`pages/QuizTake`).
 * Both hosts pass the user's shared layout column count (`usePageLayout`),
 * so the question cards render in that many masonry columns in either view.
 *
 * Presentational over the `useTakeQuiz` slice its host owns (the app's
 * "no business logic in components" rule — like `ErrandTaskList` over
 * `useErrandTasks`). Submitting is the host's concern too: both surfaces
 * render the shared 🚀 icon button (the take page in its header row, the
 * errand page's `QuizSection` in the quiz row — like the errand page's 💾
 * save) and call `take.submit()`.
 */
import styles from './QuizTakeForm.module.css';
import type { UseTakeQuizReturn } from '../../hooks/quiz/useTakeQuiz';
import ResourceState from '../ui/ResourceState';
import InlineBanner from '../ui/InlineBanner';
import MasonryGrid from '../ui/MasonryGrid';
import IconButton from '../ui/IconButton';
import ReorderButtons from '../ui/ReorderButtons';
import QuestionMatch from './QuestionMatch';
import QuestionSort from './QuestionSort';

interface QuizTakeFormProps {
  /** The `useTakeQuiz` slice (the host owns the hook: fetch, answers, submit). */
  take: UseTakeQuizReturn;
  /**
   * Question-card column count: 1 (the default) stacks the cards in a plain
   * column; >1 renders them in the shared masonry grid. Hosts pass the
   * user's `usePageLayout` column count (1 on mobile).
   */
  columns?: number;
}

export default function QuizTakeForm({ take, columns = 1 }: QuizTakeFormProps) {
  if (take.loading || take.loadError) {
    return (
      <ResourceState
        loading={take.loading}
        error={take.loadError}
        errorFallback="Failed to load the quiz"
      />
    );
  }

  if (take.questions.length === 0) {
    return <p className={styles.status}>There are no questions to answer yet.</p>;
  }

  // The question cards — rendered identically in both layouts, so the branches
  // below only differ in the wrapper (masonry vs. single column), like the
  // other list pages (Search, QuizList).
  const questionCards = take.questions.map((q, i) => (
    <div key={q.id} className={styles.question}>
      <div className={styles.promptRow}>
        <p className={styles.prompt}>
          {i + 1}. {q.prompt}
        </p>
        {q.type === 'MATCH' && (
          <IconButton icon="🧹" label="Clear all matches" onClick={() => take.clearMatches(q.id)} />
        )}
        {q.type === 'SORT' && (
          <IconButton
            icon="🧹"
            label="Return all cards to the stack"
            onClick={() => take.clearSort(q.id)}
          />
        )}
      </div>
      {q.type === 'CHOICE' ? (
        <div className={styles.options}>
          {q.options.map((opt) => {
            const selected = (take.choices[q.id] ?? []).includes(opt);
            return (
              <label
                key={opt}
                className={`${styles.option} ${selected ? styles.optionSelected : ''}`}
              >
                <input
                  type="checkbox"
                  checked={selected}
                  onChange={() => take.toggleChoice(q.id, opt)}
                />
                <span>{opt}</span>
              </label>
            );
          })}
        </div>
      ) : q.type === 'ORDER' ? (
        <div className={styles.orderList}>
          {(take.orders[q.id] ?? []).map((item, idx) => (
            <div key={`${idx}-${item}`} className={styles.orderRow}>
              <span className={styles.orderIndex}>{idx + 1}.</span>
              <span className={styles.orderItem}>{item}</span>
              <ReorderButtons
                onMoveUp={() => take.moveOrderItem(q.id, idx, -1)}
                onMoveDown={() => take.moveOrderItem(q.id, idx, 1)}
                canMoveUp={idx !== 0}
                canMoveDown={idx !== (take.orders[q.id] ?? []).length - 1}
                ariaLabelPrefix={`Move ${item}`}
              />
            </div>
          ))}
          <p className={styles.orderHint}>Put the items in the correct order — #1 is the first.</p>
        </div>
      ) : q.type === 'SORT' ? (
        <QuestionSort
          cards={q.options}
          areas={q.bins ?? []}
          placements={take.sortPlacements[q.id] ?? {}}
          onPlace={(card, area) => take.placeCard(q.id, card, area)}
          onUnplace={(card) => take.unplaceCard(q.id, card)}
        />
      ) : q.type === 'MATCH' ? (
        <QuestionMatch
          lefts={q.options.slice(0, Math.floor(q.options.length / 2))}
          rights={q.options.slice(Math.floor(q.options.length / 2))}
          matches={take.matches[q.id] ?? {}}
          onMatch={(left, right) => take.setMatch(q.id, left, right)}
          onUnmatch={(left) => take.unmatch(q.id, left)}
        />
      ) : (
        <textarea
          className={styles.textarea}
          rows={2}
          placeholder="Type your answer…"
          value={take.textAnswers[q.id] ?? ''}
          onChange={(e) => take.setTextAnswer(q.id, e.target.value)}
        />
      )}
    </div>
  ));

  return (
    <div className={styles.form}>
      {take.submitError && (
        <InlineBanner tone="error" message={take.submitError} onDismiss={take.clearSubmitError} />
      )}

      <div className={styles.list}>
        {columns > 1 ? (
          <MasonryGrid columns={columns} gap={16}>
            {questionCards}
          </MasonryGrid>
        ) : (
          questionCards
        )}
      </div>
    </div>
  );
}

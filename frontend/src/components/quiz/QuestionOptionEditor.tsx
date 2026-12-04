/**
 * QuestionOptionEditor — the "options / items / pairs" field of the question
 * form: CHOICE options, TEXT keywords (each with a 0–1 weight), ORDER items
 * (the correct sequence, reorderable), and MATCH/SORT pairs.
 *
 * Presentational over the `useQuizQuestionEdit` slice (the page owns the hook
 * and the save flow) — the same "shared form component + `use…Form` hook"
 * shape as `QuizFormFields`. It exists so the five mutually-exclusive
 * per-type editors don't inline in the `QuizQuestionEdit` page; the page only
 * dispatches on `form.type` for the Type/Scoring selects.
 */
import styles from './QuestionOptionEditor.module.css';
import type { UseQuizQuestionEditReturn } from '../../hooks/quiz/useQuizQuestionEdit';
import Button from '../ui/Button';
import IconButton from '../ui/IconButton';
import ReorderButtons from '../ui/ReorderButtons';

interface QuestionOptionEditorProps {
  /** The question form slice (the page owns the hook and the save flow). */
  form: UseQuizQuestionEditReturn;
}

export default function QuestionOptionEditor({ form }: QuestionOptionEditorProps) {
  const isPairType = form.type === 'MATCH' || form.type === 'SORT';
  const itemLabel = form.type === 'CHOICE' ? 'Option' : form.type === 'ORDER' ? 'Item' : 'Keyword';

  return (
    <div className={styles.field}>
      <span className={styles.label}>
        {form.type === 'CHOICE'
          ? 'Options (answer choices)'
          : form.type === 'ORDER'
            ? 'Items (in the correct order)'
            : form.type === 'MATCH'
              ? 'Pairs (connect each left to its right)'
              : form.type === 'SORT'
                ? 'Cards & areas (each card goes into one area)'
                : 'Keywords'}
      </span>
      {isPairType &&
        form.pairs.map((pair, i) => (
          <div key={'pair-' + i} className={styles.optionRow}>
            <input
              className={styles.input}
              value={pair.left}
              onChange={(e) => form.setPairLeft(i, e.target.value)}
              placeholder={form.type === 'SORT' ? 'Card ' + (i + 1) : 'Left ' + (i + 1)}
              aria-label={form.type === 'SORT' ? 'Card ' + (i + 1) : 'Left ' + (i + 1)}
            />
            <span className={styles.orderPos}>{'→'}</span>
            <input
              className={styles.input}
              value={pair.right}
              onChange={(e) => form.setPairRight(i, e.target.value)}
              placeholder={form.type === 'SORT' ? 'Area ' + (i + 1) : 'Right ' + (i + 1)}
              aria-label={form.type === 'SORT' ? 'Area ' + (i + 1) : 'Right ' + (i + 1)}
            />
            {form.pairs.length > 1 && (
              <IconButton
                icon="x"
                label={'Remove pair ' + (i + 1)}
                onClick={() => form.removePair(i)}
              />
            )}
          </div>
        ))}
      {!isPairType &&
        form.items.map((item, i) => (
          <div key={i} className={styles.optionRow}>
            {form.type === 'ORDER' && <span className={styles.orderPos}>{i + 1}.</span>}
            <input
              className={styles.input}
              value={item.text}
              onChange={(e) => form.setItemText(i, e.target.value)}
              placeholder={`${itemLabel} ${i + 1}`}
              aria-label={`${itemLabel} ${i + 1}`}
            />
            {form.type !== 'ORDER' && (
              <input
                className={styles.scoreInput}
                type="number"
                min={0}
                max={1}
                step={0.1}
                value={item.score}
                onChange={(e) => form.setItemScore(i, Number(e.target.value))}
                aria-label={`Weight for item ${i + 1}`}
                title="Weight (0–1)"
              />
            )}
            {form.type === 'ORDER' && (
              <ReorderButtons
                onMoveUp={() => form.moveItem(i, -1)}
                onMoveDown={() => form.moveItem(i, 1)}
                canMoveUp={i !== 0}
                canMoveDown={i !== form.items.length - 1}
                ariaLabelPrefix={`Move ${itemLabel.toLowerCase()} ${i + 1}`}
              />
            )}
            {form.items.length > 1 && (
              <IconButton
                icon="🗑️"
                label={`Remove ${itemLabel.toLowerCase()} ${i + 1}`}
                onClick={() => form.removeItem(i)}
              />
            )}
          </div>
        ))}
      <Button
        size="sm"
        className={styles.addOption}
        onClick={() => (isPairType ? form.addPair() : form.addItem())}
      >
        +{' '}
        {form.type === 'CHOICE'
          ? 'Option'
          : form.type === 'ORDER'
            ? 'Item'
            : form.type === 'MATCH'
              ? 'Pair'
              : form.type === 'SORT'
                ? 'Card & area'
                : 'Keyword'}
      </Button>
      <p className={styles.hint}>
        {form.type === 'ORDER'
          ? 'List the items in the correct order: #1 is the first item. Students see them shuffled and put them back in order.'
          : form.type === 'MATCH'
            ? 'List the pairs: each left item connects to exactly one right item. Students match the two sets.'
            : form.type === 'SORT'
              ? 'List the card → area pairs: each card goes into exactly one area, and several cards may share the same area. Students drag (or click) the cards into the right areas.'
              : 'Give each item a 0–1 weight: 1.0 = fully correct, 0.5 = half credit, 0 = no credit.'}
      </p>
    </div>
  );
}

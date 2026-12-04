/**
 * The shared "move earlier / move later" reorder control — the ↑ / ↓ button
 * pair for reordering a list item. One component, one look for the whole app:
 * the same 1px border / 6px radius / blue hover / dimmed-disabled recipe that
 * was previously hand-rolled — and drift-prone — in `pages/QuizQuestionEdit`
 * (`.orderMoveBtn`, 30px / 14px) and `components/quiz/QuizTakeForm`
 * (`.orderBtn`, 28px / 13px). Both call sites now render through here.
 *
 * `ariaLabelPrefix` drives both buttons' accessible names — the pair reads
 * "<prefix> earlier" and "<prefix> later" (e.g. "Move option 2 earlier").
 *
 * Presentational only, per the `ui/` conventions: the caller owns the two
 * move actions and which direction is disabled (first / last item). Both
 * buttons are `type="button"` so they never submit a surrounding form (the
 * take form wraps its questions in one).
 */
import styles from './ReorderButtons.module.css';

export interface ReorderButtonsProps {
  /** Move the item one step earlier (up). */
  onMoveUp: () => void;
  /** Move the item one step later (down). */
  onMoveDown: () => void;
  /** Disable "earlier" (the item is already first). Defaults to `true` (enabled). */
  canMoveUp?: boolean;
  /** Disable "later" (the item is already last). Defaults to `true` (enabled). */
  canMoveDown?: boolean;
  /**
   * Accessible-name prefix; the two buttons read `<prefix> earlier` /
   * `<prefix> later` (e.g. `ariaLabelPrefix="Move option 2"`).
   */
  ariaLabelPrefix: string;
  /** Extra class on the wrapper (rarely needed). */
  className?: string;
}

export default function ReorderButtons({
  onMoveUp,
  onMoveDown,
  canMoveUp = true,
  canMoveDown = true,
  ariaLabelPrefix,
  className,
}: ReorderButtonsProps) {
  return (
    <span className={[styles.wrap, className].filter(Boolean).join(' ')}>
      <button
        type="button"
        className={styles.btn}
        onClick={onMoveUp}
        disabled={!canMoveUp}
        aria-label={`${ariaLabelPrefix} earlier`}
      >
        ↑
      </button>
      <button
        type="button"
        className={styles.btn}
        onClick={onMoveDown}
        disabled={!canMoveDown}
        aria-label={`${ariaLabelPrefix} later`}
      >
        ↓
      </button>
    </span>
  );
}

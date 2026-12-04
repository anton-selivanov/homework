/**
 * LayoutColumnsSelect — the shared 1–4 "layout columns" control.
 *
 * Used on the list surfaces (Posts, Search, Errands, Quizzes) and the
 * detail / edit pages to choose the user's shared column preference.
 * Presentational: the value comes in as a prop and the change goes out through
 * `onChange` (wire it to `usePageLayout().setColumns`, which persists it to
 * the user's settings).
 * Hidden below the mobile breakpoint — the layout is forced to 1 column there.
 *
 * Built as a "custom select": the visible chrome (⊞ glyph, the number, the
 * chevron) is drawn by plain spans, and the real <select> sits on top of the
 * control at `opacity: 0`. Browsers are inconsistent about how much native
 * frame they draw on a <select> (some show their own border despite
 * `appearance: none; border: none`, offset from the wrapper's — a double
 * border), so hiding the element outright is the only way to guarantee one
 * consistent, single bordered control in every browser. The invisible
 * <select> still receives all clicks/keyboard (opacity never disables
 * hit-testing), opens the native option popup, and keeps the accessible
 * name/value; the decorative spans are aria-hidden.
 */
import styles from './LayoutColumnsSelect.module.css';
import { COLUMN_OPTIONS } from '../../utils/layout';

export interface LayoutColumnsSelectProps {
  /** The current column count (1–4). */
  value: number;
  /** Called with the chosen column count (1–4). */
  onChange: (columns: number) => void;
  /** Accessible name; defaults to "Layout columns". */
  label?: string;
}

export default function LayoutColumnsSelect({
  value,
  onChange,
  label = 'Layout columns',
}: LayoutColumnsSelectProps) {
  return (
    <span className={styles.wrap} title={label}>
      <span className={styles.glyph} aria-hidden="true">
        {'\u229E'}
      </span>
      <span className={styles.value} aria-hidden="true">
        {value}
      </span>
      <span className={styles.chevron} aria-hidden="true" />
      <select
        className={styles.select}
        value={value}
        aria-label={label}
        onChange={(e) => onChange(Number(e.target.value))}
      >
        {COLUMN_OPTIONS.map((n) => (
          <option key={n} value={n}>
            {n}
          </option>
        ))}
      </select>
    </span>
  );
}

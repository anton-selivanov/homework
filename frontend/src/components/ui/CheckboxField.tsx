/**
 * A labelled checkbox — the shared form-field primitive for the "toggle one
 * setting on/off" pattern (user flags, subject visibility, an errand's
 * "recurring" flag, the Settings toggles, …).
 *
 * One component, one look for the whole app: the native input stays focusable
 * and in the accessibility tree (visually hidden, NOT `display:none`) and a
 * 20px branded box is drawn in its place — filling blue with a white ✓ when
 * checked. This replaces the per-page hand-rolled `<label>` +
 * `<input type="checkbox">` blocks, which had drifted between this custom box
 * and the native accent-colour checkbox.
 *
 * The primary `label` reads first (full colour); an optional muted `hint`
 * rides along on the same line (the Settings "(…)" idiom). Clicking anywhere
 * on the row toggles the box, because the input is wrapped by the `<label>`.
 */
import type { ReactNode } from 'react';
import styles from './CheckboxField.module.css';

export interface CheckboxFieldProps {
  /** Optional id — applied to the input and wired to the label via htmlFor (a11y). */
  id?: string;
  /** The primary label text (full colour). */
  label: ReactNode;
  /** Muted detail shown after the label on the same line (e.g. "(hidden from kids)"). */
  hint?: ReactNode;
  /** Controlled checked state. */
  checked: boolean;
  /** Called with the new checked value (normalised to a boolean — no event object). */
  onChange: (checked: boolean) => void;
  /** Disables the input (e.g. for a read-only viewer). */
  disabled?: boolean;
  /**
   * Extra class on the row — for embedding the control inside a list row
   * (e.g. the errand task checklist) where it needs to grow and drop the
   * form-field padding. Kept separate from the label so the box+label markup
   * (and its look) stays identical everywhere it's used.
   */
  className?: string;
}

export default function CheckboxField({
  id,
  label,
  hint,
  checked,
  onChange,
  disabled = false,
  className,
}: CheckboxFieldProps) {
  return (
    <label className={`${styles.row} ${className ?? ''}`.trim()} htmlFor={id}>
      <input
        id={id}
        type="checkbox"
        className={styles.input}
        checked={checked}
        disabled={disabled}
        onChange={(e) => onChange(e.target.checked)}
      />
      <span className={styles.box} aria-hidden="true" />
      <span className={styles.labelText}>{label}</span>
      {hint != null && <span className={styles.hint}>{hint}</span>}
    </label>
  );
}

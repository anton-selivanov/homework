/**
 * The labelled form-field shell — a stacked `label` -> control -> `hint`, with
 * an optional red required `*` and an optional muted inline `labelAside`
 * (e.g. "(optional)") after the label.
 *
 * This is the single source of truth for the "labelled field" look across the
 * whole app (the text / select / textarea twin of `CheckboxField`).
 * `TextField`, `SelectField` and `TextAreaField` are thin wrappers around it;
 * reach for `Field` directly when the control isn't a plain text control (e.g.
 * the `ColorPicker` on the subject form) — pass the same `id` on the control
 * so the label's htmlFor stays wired for accessibility.
 */
import type { ReactNode } from 'react';
import styles from './Field.module.css';

export interface FieldProps {
  /** The label text (full colour), rendered above the control. */
  label: ReactNode;
  /** The control's id — applied to the label via htmlFor (a11y). */
  id?: string;
  /** Adds a red `*` after the label (required field). */
  required?: boolean;
  /** Muted inline text after the label (e.g. "(optional)" / "(cannot change)"). */
  labelAside?: ReactNode;
  /** Muted detail shown below the control (e.g. "a whole number from 1 to 100"). */
  hint?: ReactNode;
  /** Extra class on the wrapper (rarely needed). */
  className?: string;
  /** The control (an <input>/<select>/<textarea> or a custom control). */
  children: ReactNode;
}

export default function Field({
  label,
  id,
  required = false,
  labelAside,
  hint,
  className,
  children,
}: FieldProps) {
  const classes = [styles.field, className].filter(Boolean).join(' ');
  return (
    <div className={classes}>
      <label className={styles.label} htmlFor={id}>
        {label}
        {required && (
          <span className={styles.required} aria-hidden="true">
            *
          </span>
        )}
        {labelAside != null && <span className={styles.aside}>{labelAside}</span>}
      </label>
      {children}
      {hint != null && <p className={styles.hint}>{hint}</p>}
    </div>
  );
}

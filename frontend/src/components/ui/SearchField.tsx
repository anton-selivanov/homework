/**
 * A search input — the shared "type to search" control with a leading 🔍 icon.
 * It renders through the same labelled-field look as `TextField` (so the input,
 * focus ring and hint can't drift from the rest of the kit), but carries the
 * search-box affordance `TextField` doesn't: a magnifier icon and the extra
 * left padding it needs.
 *
 * `onChange` receives the string value (not the event), matching `TextField`.
 * Search boxes usually rely on the placeholder + a hint rather than a label, so
 * `label` is optional (omit it to render just the box).
 */
import type { ReactNode } from 'react';
import styles from './SearchField.module.css';

export interface SearchFieldProps {
  /** The input's id — applied to the `<input>` for accessibility. */
  id?: string;
  /** Optional label above the input (usually omitted for a search box). */
  label?: ReactNode;
  /** Controlled value. */
  value: string;
  /** Called with the new string value (the browser always reports a string). */
  onChange: (value: string) => void;
  placeholder?: string;
  /** Leading icon. Defaults to a magnifier. */
  icon?: ReactNode;
  /** Muted detail shown below the input (e.g. "type at least two characters…"). */
  hint?: ReactNode;
  disabled?: boolean;
  autoFocus?: boolean;
  className?: string;
}

export default function SearchField({
  id,
  label,
  value,
  onChange,
  placeholder,
  icon = '\u{1F50D}',
  hint,
  disabled = false,
  autoFocus,
  className,
}: SearchFieldProps) {
  return (
    <div className={[styles.field, className].filter(Boolean).join(' ')}>
      {label != null && (
        <label className={styles.label} htmlFor={id}>
          {label}
        </label>
      )}
      <div className={styles.controlWrap}>
        <span className={styles.icon} aria-hidden="true">
          {icon}
        </span>
        <input
          className={styles.control}
          id={id}
          type="search"
          value={value}
          placeholder={placeholder}
          disabled={disabled}
          autoFocus={autoFocus}
          onChange={(e) => onChange(e.target.value)}
        />
      </div>
      {hint != null && <p className={styles.hint}>{hint}</p>}
    </div>
  );
}

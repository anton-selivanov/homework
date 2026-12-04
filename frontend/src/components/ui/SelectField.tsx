/**
 * A labelled `<select>` — the shared form-field primitive for the "pick one"
 * pattern (role, subject, a strategy, ...). The text / select / textarea twin
 * of `CheckboxField`, built on the shared `Field` shell so one component = one
 * look (native bezel reset + the app's custom chevron) across every form.
 *
 * `onChange` receives the raw selected value as a string (the DOM normalises
 * option values) — the caller coerces as needed (e.g. `Number(v)`).
 */
import type { ReactNode } from 'react';
import Field from './Field';
import styles from './Field.module.css';

export interface SelectOption {
  value: string | number;
  label: ReactNode;
}

export interface SelectFieldProps {
  label: ReactNode;
  id?: string;
  /** The selected option value (must match an option's `value`, or `""` for the placeholder). */
  value: string | number;
  /** Called with the selected value as a string (the caller coerces, e.g. `Number(v)`). */
  onChange: (value: string) => void;
  /** The options to list. */
  options: SelectOption[];
  /** When set, renders a leading empty option with this text (e.g. "— select —" / "All subjects"). */
  placeholder?: string;
  /** Adds a red `*` after the label (required field). */
  required?: boolean;
  /** Muted inline text after the label (e.g. "(optional)"). */
  labelAside?: ReactNode;
  /** Muted detail shown below the select. */
  hint?: ReactNode;
  disabled?: boolean;
  className?: string;
}

export default function SelectField({
  label,
  id,
  value,
  onChange,
  options,
  placeholder,
  required,
  labelAside,
  hint,
  disabled = false,
  className,
}: SelectFieldProps) {
  return (
    <Field
      label={label}
      id={id}
      required={required}
      labelAside={labelAside}
      hint={hint}
      className={className}
    >
      <select
        className={`${styles.control} ${styles.select}`}
        id={id}
        value={String(value)}
        disabled={disabled}
        onChange={(e) => onChange(e.target.value)}
      >
        {placeholder != null && <option value="">{placeholder}</option>}
        {options.map((o) => (
          <option key={o.value} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </Field>
  );
}

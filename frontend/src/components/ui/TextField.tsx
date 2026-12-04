/**
 * A labelled single-line text input — the shared form-field primitive for the
 * "type a value" pattern (name, email, nickname, search, a number, a password,
 * ...). The text / select / textarea twin of `CheckboxField`, built on the
 * shared `Field` shell so one component = one look across every form.
 *
 * `onChange` receives the normalised string value (not the event), matching
 * `CheckboxField`'s `onChange(checked)`. Need an attribute not covered here?
 * Use the `Field` shell with a raw `<input>` (the primitive's escape hatch).
 */
import type { ReactNode } from 'react';
import Field from './Field';
import styles from './Field.module.css';

export type TextFieldType =
  'text' | 'email' | 'password' | 'number' | 'search' | 'tel' | 'url' | 'date' | 'time';

export interface TextFieldProps {
  label: ReactNode;
  id?: string;
  /** Controlled value (a `number` is fine for `type="number"` fields). */
  value: string | number;
  /** Called with the new string value (the browser always reports a string). */
  onChange: (value: string) => void;
  type?: TextFieldType;
  placeholder?: string;
  /** Adds a red `*` after the label (required field). */
  required?: boolean;
  /** Muted inline text after the label (e.g. "(optional)"). */
  labelAside?: ReactNode;
  /** Muted detail shown below the input. */
  hint?: ReactNode;
  disabled?: boolean;
  maxLength?: number;
  autoFocus?: boolean;
  autoComplete?: string;
  /** number: minimum value. */
  min?: number;
  /** number: maximum value. */
  max?: number;
  /** number: step. */
  step?: number;
  /** keyboard hint (e.g. "numeric"). */
  inputMode?: 'text' | 'numeric' | 'decimal' | 'email' | 'tel' | 'url';
  /** e.g. save-on-blur fields (Settings). */
  onBlur?: () => void;
  className?: string;
}

export default function TextField({
  label,
  id,
  value,
  onChange,
  type = 'text',
  placeholder,
  required,
  labelAside,
  hint,
  disabled = false,
  maxLength,
  autoFocus,
  autoComplete,
  min,
  max,
  step,
  inputMode,
  onBlur,
  className,
}: TextFieldProps) {
  return (
    <Field
      label={label}
      id={id}
      required={required}
      labelAside={labelAside}
      hint={hint}
      className={className}
    >
      <input
        className={styles.control}
        id={id}
        type={type}
        value={value}
        placeholder={placeholder}
        disabled={disabled}
        maxLength={maxLength}
        autoFocus={autoFocus}
        autoComplete={autoComplete}
        min={min}
        max={max}
        step={step}
        inputMode={inputMode}
        onBlur={onBlur}
        onChange={(e) => onChange(e.target.value)}
      />
    </Field>
  );
}

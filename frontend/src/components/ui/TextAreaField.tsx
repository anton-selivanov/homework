/**
 * A labelled multi-line `<textarea>` — the shared form-field primitive for the
 * "write some text" pattern (a description, notes, ...). The text / select /
 * textarea twin of `CheckboxField`, built on the shared `Field` shell so one
 * component = one look across every form.
 *
 * `onChange` receives the normalised string value (not the event), matching
 * `CheckboxField`'s `onChange(checked)`.
 */
import type { ReactNode } from 'react';
import Field from './Field';
import styles from './Field.module.css';

export interface TextAreaFieldProps {
  label: ReactNode;
  id?: string;
  value: string;
  /** Called with the new string value (no event object). */
  onChange: (value: string) => void;
  placeholder?: string;
  /** Adds a red `*` after the label (required field). */
  required?: boolean;
  /** Muted inline text after the label (e.g. "(optional)"). */
  labelAside?: ReactNode;
  /** Muted detail shown below the textarea. */
  hint?: ReactNode;
  disabled?: boolean;
  rows?: number;
  className?: string;
}

export default function TextAreaField({
  label,
  id,
  value,
  onChange,
  placeholder,
  required,
  labelAside,
  hint,
  disabled = false,
  rows = 3,
  className,
}: TextAreaFieldProps) {
  return (
    <Field
      label={label}
      id={id}
      required={required}
      labelAside={labelAside}
      hint={hint}
      className={className}
    >
      <textarea
        className={`${styles.control} ${styles.textarea}`}
        id={id}
        value={value}
        placeholder={placeholder}
        disabled={disabled}
        rows={rows}
        onChange={(e) => onChange(e.target.value)}
      />
    </Field>
  );
}

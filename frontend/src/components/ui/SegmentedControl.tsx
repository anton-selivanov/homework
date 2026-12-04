/**
 * A compact, mutually-exclusive segmented control — the shared "pick one of N"
 * button group. This is the editor's ✏️ source / 👁️ preview switch and the
 * schedule's Week / Month / Year switch: a row of flat buttons in a pill /
 * rounded-rect container, exactly one active.
 *
 * Centralises what was previously hand-rolled — and copy-pasted between the two
 * markdown editors — plus re-implemented in the schedule switcher. One DOM
 * shape, one CSS module, and one accessible model (`role="tablist"` /
 * `role="tab"` / `aria-selected`) so the call sites can't drift.
 *
 * `tone`:
 *   - `default` — a light, compact rounded-rect group (the editor toolbars).
 *   - `inverse` — a taller white-on-coloured pill for the dark Schedule header.
 *
 * Pure presentational + controlled: the parent owns `value` and receives the
 * next choice via `onChange`. `ui/` rule — no API calls, no domain logic.
 */
import type { ReactNode } from 'react';
import styles from './SegmentedControl.module.css';

export interface SegmentedOption {
  value: string;
  /** The visible label — plain text, or an icon node for icon-only segments. */
  label: ReactNode;
  /**
   * Accessible name + tooltip. Required when `label` is an icon (no visible
   * text); otherwise the label text already supplies the accessible name.
   */
  title?: string;
}

export type SegmentedTone = 'default' | 'inverse';

export interface SegmentedControlProps {
  /** The currently-selected option value. */
  value: string;
  /** Called with the newly-selected option value. */
  onChange: (value: string) => void;
  /** The segments (usually 2–4), in display order. */
  options: SegmentedOption[];
  /** Accessible name for the group (the `tablist` `aria-label`). */
  ariaLabel: string;
  /** `default` = light/compact; `inverse` = white-on-coloured pill. */
  tone?: SegmentedTone;
  /** Optional id on the group container. */
  id?: string;
  /** Extra class on the group container. */
  className?: string;
}

export default function SegmentedControl({
  value,
  onChange,
  options,
  ariaLabel,
  tone = 'default',
  id,
  className,
}: SegmentedControlProps) {
  const controlClass = [styles.control, tone === 'inverse' ? styles.inverse : undefined, className]
    .filter(Boolean)
    .join(' ');

  return (
    <div id={id} className={controlClass} role="tablist" aria-label={ariaLabel}>
      {options.map((opt) => {
        const selected = opt.value === value;
        const optionClass = selected ? `${styles.option} ${styles.selected}` : styles.option;
        return (
          <button
            key={opt.value}
            type="button"
            role="tab"
            aria-selected={selected}
            className={optionClass}
            title={opt.title}
            aria-label={opt.title}
            onClick={() => onChange(opt.value)}
          >
            {opt.label}
          </button>
        );
      })}
    </div>
  );
}

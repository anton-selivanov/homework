/**
 * A labelled filter `<select>` — the shared "pick a filter" dropdown for the
 * list pages (the Author/Assignee filters on ErrandList, the Subject filter on
 * the posts page). Renders an "All (N)" leading option plus one option per
 * entry, each showing its per-item count in parentheses.
 *
 * The compact, count-bearing sibling of `SelectField`: same labelled-select
 * idiom, but for the list-page filter pattern — the "All (N)" option and the
 * per-option counts are what distinguish it. Presentational only — the page
 * owns the selected id, the option list, and the counts (so the domain logic
 * that builds a label — e.g. `staffLabel` — stays with the caller).
 */
import type { ReactNode } from 'react';
import styles from './FilterSelect.module.css';

export interface FilterOption<V extends string | number = string | number> {
  value: V;
  label: ReactNode;
  /** The per-item count shown in parentheses (e.g. "Algebra (12)"). */
  count?: number;
}

export interface FilterSelectProps<V extends string | number = string | number> {
  /** The label shown before the dropdown (e.g. "Author" / "Subject"). */
  label: string;
  /** The selected id, or `null` for "All". */
  value: V | null;
  /** Called with the new id, or `null` when "All" is picked. */
  onChange: (value: V | null) => void;
  /** The options (with their per-item counts). */
  options: FilterOption[];
  /** The "All" option's text; the total count is appended (e.g. "All (12)"). */
  allLabel: string;
  /** The control's id (wired to the label for a11y). */
  id?: string;
  /** Extra class on the wrapper. */
  className?: string;
}

export default function FilterSelect<V extends string | number>({
  label,
  value,
  onChange,
  options,
  allLabel,
  id,
  className,
}: FilterSelectProps<V>) {
  const total = options.reduce((sum, o) => sum + (o.count ?? 0), 0);
  // The `<select>` only speaks strings — coerce back to the option's value
  // type (person ids are numbers, subject ids are strings).
  const toValue = (raw: string): V =>
    typeof (options[0]?.value as V) === 'number' ? (Number(raw) as V) : (raw as V);
  return (
    <label className={`${styles.filter} ${className ?? ''}`.trim()}>
      <span className={styles.filterLabel}>{label}</span>
      <span className={styles.selectWrap}>
        <select
          id={id}
          className={styles.filterSelect}
          value={value ?? ''}
          onChange={(e) => onChange(e.target.value === '' ? null : toValue(e.target.value))}
        >
          <option value="">
            {allLabel} ({total})
          </option>
          {options.map((o) => (
            <option key={o.value} value={o.value}>
              {o.label} ({o.count ?? 0})
            </option>
          ))}
        </select>
      </span>
    </label>
  );
}

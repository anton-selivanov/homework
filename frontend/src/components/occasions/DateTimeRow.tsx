/**
 * Reusable date + time field pair for occasion forms.
 * Renders the shared `TextField` primitives (a `type="date"` + a `type="time"`)
 * side by side in a single row, so they get the exact same labelled-field look
 * as every other field in the app (the date's red `*` comes from `required`).
 *
 * Takes a single `value` (`DateTimeField`) and an `onChange` patch callback,
 * so the parent owns the whole field object and this row stays presentational.
 * The field model stores 12-hour + AM/PM; this row converts to/from the
 * 24-hour value the native time input uses.
 */
import TextField from '../ui/TextField';
import type { DateTimeField, DateTimeFieldPatch } from '../../utils/timezone';
import { amPmTo24h, to12hComponents } from '../../utils/timezone';
import styles from './DateTimeRow.module.css';

interface DateTimeRowProps {
  dateLabel: string;
  timeLabel: string;
  value: DateTimeField;
  /** Called with a partial patch of the changed field(s). */
  onChange: (patch: DateTimeFieldPatch) => void;
}

export function DateTimeRow({ dateLabel, timeLabel, value, onChange }: DateTimeRowProps) {
  const { date: dateValue, time: timeValue, period } = value;
  const [hour, min] = timeValue.split(':');
  // Native `<input type="time">` speaks 24-hour "HH:MM"; the field model stores
  // 12-hour + AM/PM, so convert to 24-hour for display and back on change.
  const time24 = amPmTo24h(hour, min, period);

  return (
    <div className={styles.formRow}>
      <TextField
        type="date"
        label={dateLabel}
        required
        value={dateValue}
        onChange={(v) => onChange({ date: v })}
      />
      <TextField
        type="time"
        label={timeLabel}
        value={time24}
        onChange={(v) => {
          if (!v) return;
          const { time, period } = to12hComponents(v);
          onChange({ time, period });
        }}
      />
    </div>
  );
}

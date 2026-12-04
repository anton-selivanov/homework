/**
 * The Week / Month / Year switch for the Schedule page — the shared
 * `ui/SegmentedControl` in its `inverse` (white-on-coloured-header) tone, with
 * the domain-specific option list. Pure presentational + controlled: the
 * parent (`Schedule`) owns `value` and receives the next choice via `onChange`.
 */
import SegmentedControl, { type SegmentedOption } from '../ui/SegmentedControl';
import type { ScheduleView } from '../../types';

export interface ScheduleViewSwitcherProps {
  value: ScheduleView;
  onChange: (view: ScheduleView) => void;
}

const OPTIONS: SegmentedOption[] = [
  { value: 'week', label: 'Week' },
  { value: 'month', label: 'Month' },
  { value: 'year', label: 'Year' },
];

export default function ScheduleViewSwitcher({ value, onChange }: ScheduleViewSwitcherProps) {
  return (
    <SegmentedControl
      tone="inverse"
      ariaLabel="Schedule view"
      value={value}
      onChange={(next) => onChange(next as ScheduleView)}
      options={OPTIONS}
    />
  );
}

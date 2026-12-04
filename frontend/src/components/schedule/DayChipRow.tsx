/**
 * Mobile day selector for the schedule: a horizontal row of 7 tappable day
 * chips (name + number) for the current week. Replaces the desktop 7-column
 * header on small viewports. The selected/today states mirror `DayHeaderCell`.
 */
import styles from './DayChipRow.module.css';
import { localDateStr } from '../../utils/timezone';
import { DAY_NAMES } from '../../utils/schedule/scheduleLayout';

interface DayChipRowProps {
  weekDates: Date[];
  selectedDateStr: string;
  todayStr: string;
  onSelect: (dateStr: string) => void;
}

export default function DayChipRow({
  weekDates,
  selectedDateStr,
  todayStr,
  onSelect,
}: DayChipRowProps) {
  return (
    <div className={styles.chipRow} role="tablist" aria-label="Select a day">
      {weekDates.map((date, i) => {
        const dateStr = localDateStr(date);
        const selected = dateStr === selectedDateStr;
        const isToday = dateStr === todayStr;
        return (
          <button
            key={i}
            type="button"
            role="tab"
            aria-selected={selected}
            className={`${styles.chip} ${selected ? styles.selected : ''} ${isToday ? styles.today : ''}`}
            onClick={() => onSelect(dateStr)}
          >
            <span className={styles.dayName}>{DAY_NAMES[i]}</span>
            <span className={styles.dayNumber}>{date.getDate()}</span>
          </button>
        );
      })}
    </div>
  );
}

import styles from './DayHeaderCell.module.css';

export interface DayHeaderCellProps {
  dayName: string;
  dayNumber: number;
  isToday: boolean;
}

export default function DayHeaderCell({ dayName, dayNumber, isToday }: DayHeaderCellProps) {
  return (
    <div className={`${styles.weeklyGridDayHeader} ${isToday ? styles.today : ''}`}>
      <span className={styles.weeklyGridDayName}>{dayName}</span>
      <span className={styles.weeklyGridDayNumber}>{dayNumber}</span>
    </div>
  );
}

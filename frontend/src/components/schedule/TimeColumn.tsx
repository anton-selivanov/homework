import { HOURS } from '../../utils/schedule/scheduleLayout';
import { to12hComponents } from '../../utils/timezone';
import styles from './TimeColumn.module.css';

export default function TimeColumn() {
  return (
    <div className={styles.weeklyGridTimeColumn}>
      {HOURS.map((hour) => {
        const { time, period } = to12hComponents(`${String(hour).padStart(2, '0')}:00`);
        return (
          <div key={hour} className={styles.weeklyGridTimeSlot}>
            {time} {period}
          </div>
        );
      })}
    </div>
  );
}

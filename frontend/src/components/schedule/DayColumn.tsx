import type { MouseEvent } from 'react';
import type { TimeEvent } from '../../types';
import {
  HOURS,
  getEventStyle,
  resolveClickedHour,
  DEFAULT_OCCASION_COLOR,
} from '../../utils/schedule/scheduleLayout';
import type { EventColumn } from '../../utils/schedule/scheduleLayout';
import CurrentTimeIndicator from './CurrentTimeIndicator';
import EventBlock from './EventBlock';
import styles from './DayColumn.module.css';

export interface DayColumnProps {
  dateStr: string;
  isToday: boolean;
  events: TimeEvent[];
  layout: Map<string, EventColumn>;
  readOnly: boolean;
  currentTimePx: number;
  onSlotClick: (dateStr: string, hour: number) => void;
  onEventClick: (event: TimeEvent) => void;
}

export default function DayColumn({
  dateStr,
  isToday,
  events,
  layout,
  readOnly,
  currentTimePx,
  onSlotClick,
  onEventClick,
}: DayColumnProps) {
  const handleClick = (e: MouseEvent<HTMLDivElement>) => {
    if (readOnly) return;
    const clickedHour = resolveClickedHour(e, e.currentTarget, '[data-event-block]');
    if (clickedHour !== null) {
      onSlotClick(dateStr, clickedHour);
    }
  };

  return (
    <div
      className={`${styles.weeklyGridDayColumn} ${isToday ? styles.today : ''}`}
      onClick={handleClick}
    >
      {HOURS.map((hour) => (
        <div key={hour} className={styles.weeklyGridTimeLine} />
      ))}

      {!readOnly && <div className={styles.weeklyGridClickOverlay} />}

      {isToday && <CurrentTimeIndicator topPx={currentTimePx} />}

      {events.map((event) => (
        <EventBlock
          key={event.id}
          event={event}
          style={getEventStyle(event, layout.get(event.id))}
          color={event.color || DEFAULT_OCCASION_COLOR}
          onClick={onEventClick}
        />
      ))}
    </div>
  );
}

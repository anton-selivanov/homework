import type { CSSProperties } from 'react';
import type { TimeEvent } from '../../types';
import { formatEventTime } from '../../utils/schedule/scheduleLayout';
import styles from './EventBlock.module.css';

export interface EventBlockProps {
  event: TimeEvent;
  style: CSSProperties;
  color: string;
  onClick: (event: TimeEvent) => void;
}

export default function EventBlock({ event, style, color, onClick }: EventBlockProps) {
  return (
    <div
      className={styles.weeklyGridEvent}
      data-event-block=""
      style={{
        ...style,
        background: `linear-gradient(135deg, ${color}, ${color}dd)`,
      }}
      onClick={(e) => {
        e.stopPropagation();
        onClick(event);
      }}
    >
      <div className={styles.weeklyGridEventTitle}>{event.title}</div>
      <div className={styles.weeklyGridEventTime}>{formatEventTime(event)}</div>
    </div>
  );
}

import styles from './CurrentTimeIndicator.module.css';

export interface CurrentTimeIndicatorProps {
  /** Y offset from the top of the grid body, in px. */
  topPx: number;
}

export default function CurrentTimeIndicator({ topPx }: CurrentTimeIndicatorProps) {
  return (
    <div className={styles.weeklyGridCurrentTimeLine} style={{ top: `${topPx}px` }}>
      <div className={styles.weeklyGridCurrentTimeDot} />
    </div>
  );
}

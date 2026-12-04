import type { ReactNode } from 'react';
import CreateButton from '../ui/CreateButton';
import styles from './WeekNavBar.module.css';

export interface WeekNavBarProps {
  weekLabel: string;
  onPrev: () => void;
  onNext: () => void;
  onToday: () => void;
  onAddOccasion?: () => void;
  /** What the arrows navigate: a "day" (mobile) or a "week" (desktop). */
  navUnit?: 'day' | 'week' | 'month' | 'year';
  /** The heading shown on the left (default "Weekly Schedule"). */
  title?: string;
  /**
   * Optional view switcher rendered between the title and the nav buttons
   * (e.g. the Week / Month / Year control on the Schedule page).
   */
  viewSwitcher?: ReactNode;
}

export default function WeekNavBar({
  weekLabel,
  onPrev,
  onNext,
  onToday,
  onAddOccasion,
  navUnit = 'week',
  title = 'Weekly Schedule',
  viewSwitcher,
}: WeekNavBarProps) {
  return (
    <div className={styles.weeklyGridHeader}>
      <h2>{title}</h2>
      {viewSwitcher}
      <div className={styles.weeklyGridWeekNav}>
        <button
          className={`${styles.weeklyGridNavButton} ${styles.arrowBtn}`}
          onClick={onPrev}
          aria-label={`Previous ${navUnit}`}
        >
          ◀
        </button>
        <span className={styles.weeklyGridWeekLabel}>{weekLabel}</span>
        <button
          className={`${styles.weeklyGridNavButton} ${styles.arrowBtn}`}
          onClick={onNext}
          aria-label={`Next ${navUnit}`}
        >
          ▶
        </button>
        <button className={`${styles.weeklyGridNavButton} ${styles.todayBtn}`} onClick={onToday}>
          Today
        </button>
      </div>
      {onAddOccasion && (
        // The shared "create" affordance (the occasion glyph + a "+" badge) —
        // `ui/CreateButton` in its `inverse` tone for this dark gradient bar,
        // exactly like the posts/quiz/admin "New X" buttons.
        <CreateButton
          icon={'\u{1F4C5}\uFE0F'}
          label="New occasion"
          onClick={onAddOccasion}
          tone="inverse"
          className={styles.addOccasionBtn}
        />
      )}
    </div>
  );
}

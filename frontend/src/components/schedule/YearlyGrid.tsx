/**
 * Year view of the schedule: a 12-tile "year at a glance". Each tile shows a
 * month name, the number of occasions that fall in that month, and a short
 * hint. Clicking a tile drills down into the Month view for that month.
 *
 * Presentational only; the per-month counts are computed by the parent via the
 * pure `utils/schedule/.occasionsByMonth` helper and passed in. Editing is
 * unchanged — it happens in the week grid + occasion pages.
 */
import type { ReactNode } from 'react';
import { MONTH_NAMES } from '../../utils/schedule/monthYear';
import WeekNavBar from './WeekNavBar';
import styles from './YearlyGrid.module.css';

export interface YearlyGridProps {
  /** The year whose 12 months to display. Owned by the parent. */
  year: number;
  /** 12 occasion counts, index = 0-based month. */
  monthCounts: number[];
  onPrevYear: () => void;
  onNextYear: () => void;
  onToday: () => void;
  /** Provided only for editors (the page omits it when read-only). */
  onAddOccasion?: () => void;
  /** Drill down into the Month view for the clicked month. */
  onMonthClick: (month: number) => void;
  /** Optional view switcher rendered in the nav bar (before the prev/next buttons). */
  viewSwitcher?: ReactNode;
}

export default function YearlyGrid({
  year,
  monthCounts,
  onPrevYear,
  onNextYear,
  onToday,
  onAddOccasion,
  onMonthClick,
  viewSwitcher,
}: YearlyGridProps) {
  const total = monthCounts.reduce((sum, n) => sum + n, 0);

  return (
    <div className={styles.yearlyGridContainer}>
      <WeekNavBar
        title="Yearly Schedule"
        weekLabel={String(year)}
        onPrev={onPrevYear}
        onNext={onNextYear}
        onToday={onToday}
        onAddOccasion={onAddOccasion}
        navUnit="year"
        viewSwitcher={viewSwitcher}
      />

      <div className={styles.monthTiles}>
        {MONTH_NAMES.map((name, i) => {
          const count = monthCounts[i] || 0;
          return (
            <button
              key={name}
              type="button"
              className={`${styles.monthTile} ${count === 0 ? styles.empty : ''}`}
              onClick={() => onMonthClick(i)}
            >
              <span className={styles.monthName}>{name}</span>
              <span className={styles.monthCount}>{count}</span>
              <span className={styles.monthHint}>
                {count === 0
                  ? 'No occasions'
                  : `${count} ${count === 1 ? 'occasion' : 'occasions'}`}
              </span>
            </button>
          );
        })}
      </div>

      {total > 0 && (
        <div className={styles.total}>
          {total} {total === 1 ? 'occasion' : 'occasions'} in {year}
        </div>
      )}
    </div>
  );
}

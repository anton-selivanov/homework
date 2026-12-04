import styles from './Schedule.module.css';
import WeeklyGrid from '../components/schedule/WeeklyGrid';
import MonthlyGrid from '../components/schedule/MonthlyGrid';
import YearlyGrid from '../components/schedule/YearlyGrid';
import ScheduleViewSwitcher from '../components/schedule/ScheduleViewSwitcher';
import Fab from '../components/ui/Fab';
import { useSchedulePage } from '../hooks/occasions/useSchedulePage';
import { useIsMobile } from '../hooks/core/useMediaQuery';
import ResourceState from '../components/ui/ResourceState';

/**
 * The Schedule page: the occasions/errand calendar with Week / Month / Year
 * views (switcher at the top) and their create/edit affordances. State, data,
 * and navigation live in `useSchedulePage`; this component only renders them.
 * Editing is unchanged across views — it happens in the week grid and the
 * occasion detail/edit pages (drill down: Year → Month → Week).
 */
export default function SchedulePage() {
  const {
    loading,
    error,
    timeEvents,
    currentWeekStart,
    setCurrentWeekStart,
    handleAddEvent,
    handleEditEventNavigate,
    handleViewEvent,
    handleOccasionAdd,
    readOnly,
    refetch,
    view,
    setView,
    monthAnchor,
    year,
    monthCounts,
    handlePrevMonth,
    handleNextMonth,
    handleMonthToday,
    handlePrevYear,
    handleNextYear,
    handleYearToday,
    handleDayClick,
    handleMonthClick,
  } = useSchedulePage();
  const isMobile = useIsMobile();

  if (loading || error) {
    return (
      <ResourceState
        className={styles.container}
        loading={loading}
        error={error}
        onRetry={refetch}
        errorFallback="Failed to load events"
      />
    );
  }

  const viewSwitcher = <ScheduleViewSwitcher value={view} onChange={setView} />;

  return (
    <div className={styles.container}>
      <div className={styles.scheduleWrapper}>
        {view === 'week' && (
          <WeeklyGrid
            events={timeEvents}
            onAddEvent={handleAddEvent}
            onEditEventNavigate={handleEditEventNavigate}
            onEventClick={handleViewEvent}
            onAddOccasion={handleOccasionAdd}
            readOnly={readOnly}
            onWeekChange={(weekStart) => setCurrentWeekStart(weekStart)}
            currentWeekStart={currentWeekStart}
            viewSwitcher={viewSwitcher}
          />
        )}
        {view === 'month' && (
          <MonthlyGrid
            events={timeEvents}
            year={monthAnchor.year}
            month={monthAnchor.month}
            onPrevMonth={handlePrevMonth}
            onNextMonth={handleNextMonth}
            onToday={handleMonthToday}
            onAddOccasion={readOnly ? undefined : handleOccasionAdd}
            onDayClick={handleDayClick}
            onEventClick={handleViewEvent}
            viewSwitcher={viewSwitcher}
          />
        )}
        {view === 'year' && (
          <YearlyGrid
            year={year}
            monthCounts={monthCounts}
            onPrevYear={handlePrevYear}
            onNextYear={handleNextYear}
            onToday={handleYearToday}
            onAddOccasion={readOnly ? undefined : handleOccasionAdd}
            onMonthClick={handleMonthClick}
            viewSwitcher={viewSwitcher}
          />
        )}
      </div>

      {!readOnly && isMobile && <Fab label="Occasion" icon="+" onClick={handleOccasionAdd} />}
    </div>
  );
}

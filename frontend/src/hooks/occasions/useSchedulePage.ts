import { useState, useMemo } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { useUser } from '../../context/UserContext';
import { canEdit } from '../../domain/permissions';
import { products } from '../../api/products';
import { assignments } from '../../api/assignments';
import { users } from '../../api/users';
import { useFetchResource } from '../core/useFetchResource';
import { occasionToTimeEvents } from '../../utils/schedule/occasionMapping';
import { toOccasions } from '../../utils/mapping/productMapping';
import { toErrands } from '../../utils/mapping/assignmentMapping';
import { isMyErrand, errandToTimeEvent } from '../../utils/schedule/errandMapping';
import { getWeekStartStr, formatHourMinute } from '../../utils/timezone';
import { buildEditOccasionUrl } from '../../utils/schedule/scheduleNav';
import { useScheduleView } from './useScheduleView';
import type { TimeEvent, ScheduleView, UserRef } from '../../types';
import type { YearMonth } from '../../utils/schedule/monthYear';

export interface UseSchedulePageReturn {
  loading: boolean;
  error: Error | null;
  timeEvents: TimeEvent[];
  currentWeekStart: string;
  setCurrentWeekStart: (weekStart: string) => void;
  handleAddEvent: (event: TimeEvent) => void;
  handleEditEventNavigate: (event: TimeEvent) => void;
  handleViewEvent: (event: TimeEvent) => void;
  handleOccasionAdd: () => void;

  // ── View (week / month / year) + their navigation anchors ──────────────────
  /** Which view is shown; the page branches on this. */
  view: ScheduleView;
  setView: (view: ScheduleView) => void;
  /** Month-view anchor (0-based month). */
  monthAnchor: YearMonth;
  /** Year-view anchor. */
  year: number;
  /** Per-month occasion counts for the year view (index = 0-based month). */
  monthCounts: number[];
  handlePrevMonth: () => void;
  handleNextMonth: () => void;
  handleMonthToday: () => void;
  handlePrevYear: () => void;
  handleNextYear: () => void;
  handleYearToday: () => void;
  /** (Month view) drill into the Week view for the clicked date. */
  handleDayClick: (dateStr: string) => void;
  /** (Year view) drill into the Month view for the clicked month. */
  handleMonthClick: (month: number) => void;

  /** True when the current role cannot create/edit occasions (READER/guest). */
  readOnly: boolean;
  refetch: () => void;
}

/**
 * Hook to encapsulate the logic for the Schedule page.
 * Handles event fetching, week navigation, and event management actions.
 *
 * Also surfaces the current user's errands on their due dates — both the
 * work assigned to them and the ones they own (to check progress and plan
 * correction work). The tickets read the staff-only 5-table assignment API
 * (refactor plan step 5.3, slice 7), so the fetch is gated on EDITOR+; for
 * READER/guest the grid simply shows occasions.
 *
 * Authorization is centralized here as a single `readOnly` flag: the page
 * passes it to the grid (which blocks slot-clicks and hides the click overlay)
 * and uses it to omit the create/edit affordances for non-editors.
 */
export function useSchedulePage(): UseSchedulePageReturn {
  const navigate = useNavigate();
  const location = useLocation();
  const { user, role } = useUser();

  const readOnly = !canEdit(role);

  // Occasions: the schedule's reads (refactor plan step 5.3, calendar slice) travel
  // the 5-table product API — the occasions are the `kind=occasion` rows, narrowed to
  // the legacy `Occasion` shape by `toOccasions` (the subject rows the badges resolve
  // against travel the same way). The detail/edit pages and every write still travel
  // the legacy endpoints (the ids are the adapter's bridge ids).
  const {
    data: occasionPage,
    error,
    loading,
    refetch,
  } = useFetchResource(() => products.getProducts('occasion', undefined, 0, 100), []);
  const { data: subjectPage } = useFetchResource(
    () => products.getProducts('subject', undefined, 0, 100),
    [],
  );

  const allOccasions = useMemo(
    () => toOccasions(occasionPage?.items ?? [], subjectPage?.items ?? []),
    [occasionPage, subjectPage],
  );
  const occasionEvents = allOccasions.flatMap(occasionToTimeEvents);

  // My errands (owner OR assignee) with a due date, on that date (refactor plan
  // step 5.3, slice 7 — the re-point of the legacy "my errands" strip): the tickets
  // read the 5-table assignment API (staff-only, like the legacy errand endpoint
  // they replace; the service self-heals the mirror before the read) and are
  // narrowed to the legacy `Errand` shape by `toErrands` — the description from the
  // errand's post base product (`?kind=post`, via the `legacyId` bridge), the badge
  // against the already-fetched subject rows, the names from the staff list.
  // "Mine" keeps the legacy client-side rule (`isMyErrand`: owner OR assignee —
  // the assignment API only filters by assignee, so the owner half stays
  // client-side). The grid still navigates by the bridge id (the detail read and
  // every write travel the legacy endpoints). Non-fatal: a failure here never
  // blocks the occasion calendar.
  const errandFetchEnabled = !readOnly && user != null;
  const { data: rawAssignments } = useFetchResource(
    () => assignments.getAssignments(undefined, undefined, 0, 100),
    [],
    { enabled: errandFetchEnabled },
  );
  const { data: rawPostRows } = useFetchResource(
    () => products.getProducts('post', undefined, 0, 100),
    [],
    { enabled: errandFetchEnabled },
  );
  const { data: rawStaff } = useFetchResource<UserRef[]>(() => users.getStaffUsers(), [], {
    enabled: errandFetchEnabled,
  });
  const errandEvents = useMemo(
    () =>
      toErrands(
        rawAssignments?.items ?? [],
        rawPostRows?.items ?? [],
        subjectPage?.items ?? [],
        rawStaff ?? [],
      )
        .filter((e) => isMyErrand(e, user))
        .map((e) => errandToTimeEvent(e))
        .filter((ev): ev is TimeEvent => ev !== null),
    [rawAssignments, rawPostRows, subjectPage, rawStaff, user],
  );

  const timeEvents = [...occasionEvents, ...errandEvents];

  const [currentWeekStart, setCurrentWeekStart] = useState<string>(() => getWeekStartStr());

  /**
   * Empty-slot click: open the Add Occasion form pre-filled for that slot
   * (start = clicked hour, end = the draft's default +1h) instead of creating
   * directly — the user still has to supply a title before saving.
   */
  const handleAddEvent = (event: TimeEvent) => {
    navigate(
      buildEditOccasionUrl({
        returnTo: location.pathname + location.search,
        start: event.date,
        end: event.date,
        startTime: formatHourMinute(event.startHour, event.startMinute),
        endTime: formatHourMinute(event.endHour, event.endMinute),
      }),
    );
  };

  const handleEditEventNavigate = (event: TimeEvent) => {
    navigate(
      buildEditOccasionUrl({
        occasionId: event.occasionId,
        returnTo: location.pathname + location.search,
      }),
    );
  };

  const handleViewEvent = (event: TimeEvent) => {
    // Errand blocks open the errand detail page; occasions keep their view.
    if (event.errandId != null) {
      navigate(`/errands/${event.errandId}`);
      return;
    }
    navigate(`/schedule/occasion?occasionId=${event.occasionId}&weekStart=${currentWeekStart}`);
  };

  const handleOccasionAdd = () => {
    navigate(buildEditOccasionUrl({ returnTo: location.pathname + location.search }));
  };

  // ── View (week / month / year) + their navigation anchors ─────────────────
  // Extracted into `useScheduleView` so the anchor/shift/drill-down logic is
  // a self-contained, independently testable hook.
  const scheduleView = useScheduleView({ occasions: allOccasions, setCurrentWeekStart });
  const {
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
  } = scheduleView;

  return {
    loading,
    error,
    timeEvents,
    currentWeekStart,
    setCurrentWeekStart,
    handleAddEvent,
    handleEditEventNavigate,
    handleViewEvent,
    handleOccasionAdd,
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
    readOnly,
    refetch,
  };
}

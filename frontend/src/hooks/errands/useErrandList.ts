/**
 * State + data orchestration for the Errand list page (`/errands`, EDITOR+).
 *
 * Loads the errands' assignment rows (the 5-table re-point, refactor plan step 5.3
 * slice 5) plus the staff list, and owns: the inline "create errand" toggle, the
 * author/assignee filters, and the per-person counts shown in the filter dropdowns. Filtering and sorting
 * happen client-side over the one full fetch — small staff scale, instant
 * updates, and the counts stay stable while filtering (see the backend's
 * "filter in memory at this scale" note on `ErrandService.list`). Infinite
 * scroll pages the filtered list in chunks of `pageSize` (client-side paging
 * over the full fetch — the data set is small, this is a display window).
 *
 * The assignee filter **defaults to the signed-in user** — "my errands
 * first": the list opens showing the work assigned to you. Picking "All" in
 * the dropdown (or Clear) reverts to the full list.
 *
 * Sort order: due date ascending (earliest on top), errands without a due
 * date last (they aren't urgent), ties broken newest-first.
 *
 * The page stays presentational (mirrors the `usePostsPage` → `Completed`
 * split); the create form is delegated to the presentational `ErrandCreator`
 * component.
 */
import { useMemo, useState, useCallback } from 'react';
import { assignments } from '../../api/assignments';
import { products } from '../../api/products';
import { users } from '../../api/users';
import { getUserId } from '../../api/session';
import type { Errand, Subject, UserRef } from '../../types';
import { toErrands } from '../../utils/mapping/assignmentMapping';
import { toSubjects } from '../../utils/mapping/productMapping';
import { useFetchResource } from '../core/useFetchResource';
import { useSettings } from '../../context/SettingsContext';
import { useVisibleWindow } from '../core/useVisibleWindow';
import { useErrandArchive } from './useErrandArchive';

export interface UseErrandListReturn {
  /** The visible errands: filtered by author/assignee, sorted by due date. */
  errands: Errand[];
  loading: boolean;
  loadError: Error | null;
  refetch: () => void;
  /** Total number of visible errands (for the "showing X of Y" header). */
  total: number;
  /** Infinite scroll: more errands exist beyond the loaded pages. */
  hasMore: boolean;
  /** Infinite scroll: a page load is in flight. */
  loadingMore: boolean;
  /** Infinite scroll: append the next page (no-op unless `hasMore`). */
  loadMore: () => void;
  showCreator: boolean;
  setShowCreator: (value: boolean) => void;
  /** Staff users for the filter dropdowns (from GET /user). */
  staff: UserRef[];
  /** All subjects (from GET /subject) — lets the card's subject badge use
   *  the subject's own color. */
  subjects: Subject[];
  /** Author filter: the owner id, or `null` for "all". */
  ownerFilter: number | null;
  setOwnerFilter: (value: number | null) => void;
  /** Assignee filter: the assignee id, or `null` for "all".
   *  Defaults to the signed-in user ("my errands first"). */
  assigneeFilter: number | null;
  setAssigneeFilter: (value: number | null) => void;
  /** Reset the author/assignee filters to their defaults (all authors, my errands). */
  resetFilters: () => void;
  /** True while the author/assignee filters are at their default — disables the reset control. */
  filtersAtDefault: boolean;
  /** When true, the list shows soft-archived errands; false shows active ones. */
  showArchived: boolean;
  setShowArchived: (value: boolean) => void;
  /** Whether the current user can archive/unarchive the given errand. */
  canArchive: (errand: Errand) => boolean;
  /** Soft-archive an errand (owner/ADMIN only). Refetches the list on success. */
  archiveErrand: (errand: Errand) => Promise<void>;
  /** Un-archive an errand (owner/ADMIN only). */
  unarchiveErrand: (errand: Errand) => Promise<void>;
  /** In-flight archive/unarchive errand id (to disable the button), or `null`. */
  archivingId: string | null;
  /** A failed archive/unarchive (surfaced as an error banner), or `''`. */
  archiveError: string;
  dismissArchiveError: () => void;
  /** How many errands each person owns (computed over the unfiltered list). */
  ownerCounts: Record<number, number>;
  /** How many errands each person is assigned (over the unfiltered list). */
  assigneeCounts: Record<number, number>;
}

/** Due date ascending, no-due-date last, ties newest-first. */
function sortErrands(list: Errand[]): Errand[] {
  return [...list].sort((a, b) => {
    const ad = a.dueAt ? new Date(a.dueAt).getTime() : Number.POSITIVE_INFINITY;
    const bd = b.dueAt ? new Date(b.dueAt).getTime() : Number.POSITIVE_INFINITY;
    if (ad !== bd) return ad - bd;
    const ac = a.createdAt ? new Date(a.createdAt).getTime() : 0;
    const bc = b.createdAt ? new Date(b.createdAt).getTime() : 0;
    return bc - ac;
  });
}

function countBy(list: Errand[], pick: (e: Errand) => number | undefined): Record<number, number> {
  const counts: Record<number, number> = {};
  for (const e of list) {
    const id = pick(e);
    if (id != null) counts[id] = (counts[id] ?? 0) + 1;
  }
  return counts;
}

export function useErrandList(): UseErrandListReturn {
  const { settings } = useSettings();
  // The errand list's reads travel the 5-table assignment API (the tickets are
  // staff-only, like the legacy errands they replace) — paged, so at staff scale we
  // fetch one large page up front and window it client-side. The shapes the page
  // still renders (the legacy `Errand`) are bridged by `toErrands`: the description
  // + subject badge come from the errand's post base product (`?kind=post` rows via
  // the `legacyId` bridge), the badge name/color from the `?kind=subject` rows, and
  // the archive state is `specs.archivedAt` (the mirror stamps it from the legacy
  // instance row while the archive write stays legacy).
  const {
    data: rawPage,
    loading,
    error,
    refetch,
  } = useFetchResource(() => assignments.getAssignments(undefined, undefined, 0, 100), []);
  const { data: rawStaff } = useFetchResource<UserRef[]>(() => users.getStaffUsers(), []);
  const { data: rawSubjectRows } = useFetchResource(
    () => products.getProducts('subject', undefined, 0, 100),
    [],
  );
  const { data: rawPostRows } = useFetchResource(
    () => products.getProducts('post', undefined, 0, 100),
    [],
  );

  const [showCreator, setShowCreator] = useState(false);
  const [ownerFilter, setOwnerFilter] = useState<number | null>(null);
  // Default to the signed-in user's id (lazy initializer — read once from
  // the session, so "my errands" are what the list opens on); `null` when
  // unauthenticated, which degrades to the unfiltered list.
  const [assigneeFilter, setAssigneeFilter] = useState<number | null>(getUserId);
  // Active errands by default; the "Archived" toggle swaps to the archived set.
  const [showArchived, setShowArchived] = useState(false);

  // Reset returns the filters to the default view — all authors, assigned to me
  // ("my errands first"), the same state the list opens on. (Not "All" for the
  // assignee, which would drop the user's default.) `filtersAtDefault` gates the
  // reset control: it's disabled while the filters already sit at this default.
  const resetFilters = useCallback(() => {
    setOwnerFilter(null);
    setAssigneeFilter(getUserId());
  }, []);
  const filtersAtDefault = ownerFilter == null && assigneeFilter === getUserId();

  const all = useMemo(
    () =>
      toErrands(
        rawPage?.items ?? [],
        rawPostRows?.items ?? [],
        rawSubjectRows?.items ?? [],
        rawStaff ?? [],
      ),
    [rawPage, rawPostRows, rawSubjectRows, rawStaff],
  );
  // The subject badges the cards render (name + color) — the legacy `Subject` shape
  // bridged from the subject product rows.
  const subjects = useMemo(() => toSubjects(rawSubjectRows?.items ?? []), [rawSubjectRows]);

  const filtered = useMemo(() => {
    // Archived and active are mutually exclusive buckets — the archived filter
    // is applied first, then the owner/assignee filters.
    const byArchive = all.filter((e) => Boolean(e.archivedAt) === showArchived);
    const visible = byArchive.filter(
      (e) =>
        (ownerFilter == null || e.ownerId === ownerFilter) &&
        (assigneeFilter == null || e.assigneeId === assigneeFilter),
    );
    return sortErrands(visible);
  }, [all, ownerFilter, assigneeFilter, showArchived]);

  // Infinite scroll over the filtered list: reveals `pageSize` items initially,
  // `showMore` extends the window as the user scrolls.
  const { visibleItems, hasMore, loadingMore, showMore, total } = useVisibleWindow(
    filtered,
    settings.pageSize ?? 10,
  );

  const ownerCounts = useMemo(() => countBy(all, (e) => e.ownerId), [all]);
  const assigneeCounts = useMemo(() => countBy(all, (e) => e.assigneeId), [all]);

  // --- Archive / unarchive (owner or ADMIN only) — the shared slice ---
  // The list's per-card archive buttons drive it directly (per-errand form).
  const archive = useErrandArchive({ refetch });

  return {
    errands: visibleItems,
    loading,
    loadError: error,
    refetch,
    total,
    hasMore,
    loadingMore,
    loadMore: showMore,
    showCreator,
    setShowCreator,
    staff: rawStaff ?? [],
    subjects,
    ownerFilter,
    setOwnerFilter,
    assigneeFilter,
    setAssigneeFilter,
    resetFilters,
    filtersAtDefault,
    ownerCounts,
    assigneeCounts,
    showArchived,
    setShowArchived,
    canArchive: archive.canArchive,
    archiveErrand: archive.archive,
    unarchiveErrand: archive.unarchive,
    archivingId: archive.archivingId,
    archiveError: archive.archiveError,
    dismissArchiveError: archive.dismissArchiveError,
  };
}

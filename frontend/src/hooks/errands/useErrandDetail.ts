/**
 * State + data orchestration for the Errand detail page (`/errands/:id`, EDITOR+).
 *
 * Loads the errand off the 5-table model (refactor plan step 5.3, slice 6): the
 * ticket row (GET /assignment/legacy/:id), the errand's products (post base, subject,
 * the SIMPLE task checklist, the linked quiz bank) and the ticket's autofacts
 * (GET /record?assignment=… — the checklist's done/proof states, the quiz takes, the
 * habit ticks), adapted to the legacy `Errand` shape by `toErrandDetail`. The route
 * still carries the legacy id (the write path — task/quiz/habit mutations, delete,
 * archive — travels the legacy endpoints; each one refetches through this hook, and
 * the read-time self-heal keeps the mirrors fresh).
 *
 * And composes the narrow-slice hooks:
 *   - `useErrandTasks`   — SIMPLE task actions (toggle / add / remove / weight / proof links);
 *   - `useConfirmDelete` — the delete flow (confirm → delete → navigate back);
 *   - `useErrandArchive` — the owner/ADMIN archive/unarchive toggle.
 * The `tasks` slice is re-exposed as a single object (so the page can hand it
 * straight to `ErrandKindContent` / `SealedErrandView` without fanning it out
 * into a dozen props), and the delete/archive slices keep one controller here
 * while staying testable on their own.
 *
 * The inline edit FORM lives in the shared `useErrandForm` (the same hook
 * `ErrandCreator` uses for create) — the page composes the two directly, so
 * this hook is not a pass-through over it.
 */
import { useCallback } from 'react';
import { assignments } from '../../api/assignments';
import { products } from '../../api/products';
import { records } from '../../api/records';
import { errands } from '../../api/errands';
import { users } from '../../api/users';
import type { Errand } from '../../types';
import { toErrandDetail } from '../../utils/mapping/assignmentMapping';
import { useFetchResource } from '../core/useFetchResource';
import { useConfirmDelete } from '../core/useConfirmDelete';
import { useErrandTasks, type UseErrandTasksReturn } from './useErrandTasks';
import { useErrandArchive } from './useErrandArchive';

export interface UseErrandDetailOptions {
  id: string | undefined;
  /** Navigation callback (the page owns the router). Used to leave on delete. */
  onNavigate: (path: string) => void;
}

export interface UseErrandDetailReturn {
  // Loaded errand + fetch state
  errand: Errand | null;
  loading: boolean;
  loadError: Error | null;
  notFound: boolean;
  refetch: () => void;
  // Tasks (SIMPLE errands) — the whole `useErrandTasks` slice as one object.
  tasks: UseErrandTasksReturn;
  // Delete errand
  /** Confirm-dialog open state (the errand is the implicit target). */
  deleteOpen: boolean;
  requestDelete: () => void;
  cancelDelete: () => void;
  deleting: boolean;
  deleteError: string;
  dismissDeleteError: () => void;
  handleConfirmDelete: () => Promise<void>;
  // Archive (owner/ADMIN only) — soft-archives or restores the errand.
  /** Whether the current user may archive/unarchive this errand. */
  canArchive: () => boolean;
  /** True while an archive/unarchive request is in flight (guards double-clicks). */
  archiving: boolean;
  archiveError: string;
  dismissArchiveError: () => void;
  /** Toggle the errand's archived state (the page reads `errand.archivedAt`). Self-guards while in flight. */
  toggleArchive: () => Promise<void>;
}

export function useErrandDetail({ id, onNavigate }: UseErrandDetailOptions): UseErrandDetailReturn {
  // Route params arrive as strings and ARE the ids (the backend serves them
  // by its own UUIDs). `enabled` gates the fetch on a non-empty id, so a
  // malformed route skips the request.
  const errandId = id ?? '';
  const {
    data: errand,
    loading,
    error,
    refetch,
  } = useFetchResource<Errand | null>(
    async () => {
      // Refactor plan step 5.3, slice 6 — the detail read off the 5-table model:
      // the ticket row (by its legacy id), the errand's products (the post base
      // carries description + subject; the task checklist + the linked quiz bank are
      // separate products) and the ticket's autofacts (task states, quiz takes,
      // habit ticks). `toErrandDetail` adapts them to the legacy `Errand` shape the
      // page renders (the ids re-bound through the `legacyId` bridge).
      const [assignment, postRows, subjectRows, taskRows, quizRows, staff] = await Promise.all([
        assignments.getAssignmentByLegacyId(errandId),
        products.getProducts('post', undefined, 0, 100),
        products.getProducts('subject', undefined, 0, 100),
        products.getProducts('task', undefined, 0, 100),
        products.getProducts('quiz', undefined, 0, 100),
        users.getStaffUsers(),
      ]);
      if (!assignment) return null;
      const { items: factItems } = await records.getRecords(
        undefined,
        undefined,
        0,
        100,
        assignment.id,
      );
      return toErrandDetail({
        assignment,
        postRows: postRows.items,
        subjectRows: subjectRows.items,
        taskRows: taskRows.items,
        quizRows: quizRows.items,
        staff,
        records: factItems,
      });
    },
    [errandId],
    { enabled: errandId !== '' },
  );

  const notFound = !loading && !error && errand === null;

  // SIMPLE task actions (toggle / add / remove / weight / proof links).
  const tasks = useErrandTasks({ errand, refetch });

  // Delete errand (confirm → delete → navigate back to the list).
  const {
    confirm: deleteOpen,
    request: requestDelete,
    cancel: cancelDelete,
    confirmDelete: handleConfirmDelete,
    deleting,
    deleteError,
    dismissError: dismissDeleteError,
  } = useConfirmDelete({
    canDelete: errand != null,
    onDelete: async () => {
      if (errand) await errands.deleteErrand(errand.id);
    },
    onSuccess: () => onNavigate('/errands'),
    defaultErrorMessage: 'Failed to delete errand',
  });

  // Archive (owner/ADMIN only — the server enforces the same rule). The shared
  // `useErrandArchive` slice is per-errand (archive/unarchive + archivingId);
  // here we adapt it to this single-errand top-bar's toggle interface. Toggling
  // from the detail page sends the user back to the list (matching delete),
  // where the errand now appears under the matching archived/active filter.
  const archive = useErrandArchive({
    refetch,
    onDone: () => onNavigate('/errands'),
  });
  const { canArchive: canArchiveFor, archive: archiveIt, unarchive: unarchiveIt } = archive;
  const canArchive = useCallback(
    () => (errand ? canArchiveFor(errand) : false),
    [errand, canArchiveFor],
  );
  const archiving = archive.archivingId != null;
  const toggleArchive = useCallback(async () => {
    if (!errand) return;
    if (errand.archivedAt) await unarchiveIt(errand);
    else await archiveIt(errand);
  }, [errand, archiveIt, unarchiveIt]);

  return {
    errand,
    loading,
    loadError: error,
    notFound,
    refetch,
    tasks,
    deleteOpen,
    requestDelete,
    cancelDelete,
    deleting,
    deleteError,
    dismissDeleteError,
    handleConfirmDelete,
    canArchive,
    archiving,
    archiveError: archive.archiveError,
    dismissArchiveError: archive.dismissArchiveError,
    toggleArchive,
  };
}

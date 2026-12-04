/**
 * State + data orchestration for the occasion detail page
 * (`/schedule/occasion?occasionId=…`).
 *
 * Owns the occasion fetch (`useFetchResource`), the history-aware back
 * navigation (`useBack` — to the grid or wherever the user came from), the edit
 * navigation (the
 * shared `buildEditOccasionUrl` with a `returnTo` deep-link back here), and the
 * delete flow (`useConfirmDelete`). The page stays thin and presentational —
 * the same "page = view, hook = controller" shape as `usePostDetailPage`,
 * `useErrandDetail`, and `useQuizDetail`.
 */
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { occasion as occasionApi } from '../../api/occasion';
import { products as productsApi } from '../../api/products';
import type { Occasion } from '../../types';
import { toOccasion } from '../../utils/mapping/productMapping';
import { buildEditOccasionUrl } from '../../utils/schedule/scheduleNav';
import { useFetchResource } from '../core/useFetchResource';
import { useConfirmDelete } from '../core/useConfirmDelete';
import { useBack } from '../core/useBack';

export interface UseOccasionDetailPageReturn {
  /** The occasion id from the query string (empty when absent). */
  occasionId: string;
  // Occasion + fetch state
  occasion: Occasion | null;
  loading: boolean;
  loadError: Error | null;
  refetch: () => void;
  // Navigation
  /** Back through history (to the grid or wherever you came from); falls back to the schedule. */
  handleBack: () => void;
  /** Navigate to the occasion editor, deep-linking back here on save. */
  handleEdit: () => void;
  // Delete flow
  deleteOpen: boolean;
  requestDelete: () => void;
  cancelDelete: () => void;
  handleConfirmDelete: () => Promise<void>;
  deleting: boolean;
  deleteError: string;
  dismissDeleteError: () => void;
}

export function useOccasionDetailPage(): UseOccasionDetailPageReturn {
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams] = useSearchParams();

  const occasionIdParam = searchParams.get('occasionId');
  const occasionId = occasionIdParam ?? '';
  const idValid = occasionId !== '';

  const {
    data: occasion,
    loading,
    error,
    refetch,
  } = useFetchResource<Occasion | null>(
    async () => {
      // The read (refactor plan step 5.3, slice 4) travels the 5-table product API:
      // the occasion is the `kind=occasion` row resolved from its legacy id (the
      // page still navigates by the legacy id), narrowed to the legacy shape by
      // `toOccasion`. The delete below still travels the legacy endpoint (the write
      // path moves in Phase 6).
      const row = await productsApi.getProductByLegacyId(occasionId, 'occasion');
      if (!row) return null;
      // The subject badge resolves against the `kind=subject` rows; a failure here
      // is non-fatal (subjectId degrades to undefined — the adapter's own rule).
      const subjectPage = await productsApi
        .getProducts('subject', undefined, 0, 100)
        .catch(() => null);
      return toOccasion(row, subjectPage?.items ?? []);
    },
    [occasionId],
    { enabled: idValid },
  );

  // Back through the browser history (schedule grid, search, …) so a visit
  // reached from search returns there; only a direct open (no history) falls
  // back to the schedule. (Same `useBack` pattern as PostDetail / ErrandDetail.)
  // The grid's `weekStart` rides along in the grid's own URL, so it's restored
  // automatically when we go back to it.
  const handleBack = useBack('/schedule');

  const handleEdit = () => {
    if (!occasion) return;
    navigate(
      buildEditOccasionUrl({
        occasionId: occasion.id,
        returnTo: location.pathname + location.search,
      }),
    );
  };

  // Delete flow: confirm → delete → navigate back to the schedule.
  const {
    confirm: deleteOpen,
    request: requestDelete,
    cancel: cancelDelete,
    confirmDelete: handleConfirmDelete,
    deleting,
    deleteError,
    dismissError: dismissDeleteError,
  } = useConfirmDelete({
    canDelete: occasion != null,
    onDelete: async () => {
      if (occasion) await occasionApi.deleteOccasion(occasion.id);
    },
    onSuccess: handleBack,
    defaultErrorMessage: 'Failed to delete occasion',
  });

  return {
    occasionId,
    occasion,
    loading,
    loadError: error,
    refetch,
    handleBack,
    handleEdit,
    deleteOpen,
    requestDelete,
    cancelDelete,
    handleConfirmDelete,
    deleting,
    deleteError,
    dismissDeleteError,
  };
}

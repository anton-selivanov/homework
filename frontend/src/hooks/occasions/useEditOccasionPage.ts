import { useSearchParams, useNavigate } from 'react-router-dom';
import { products } from '../../api/products';
import { useFetchResource } from '../core/useFetchResource';
import { toOccasion } from '../../utils/mapping/productMapping';
import type { Occasion } from '../../types';

export interface UseEditOccasionPageReturn {
  existingOccasion: Occasion | null;
  loading: boolean;
  returnTo: string | null;
  initialStart: string | undefined;
  initialEnd: string | undefined;
  initialStartTime: string | undefined;
  initialEndTime: string | undefined;
  navigate: (path: string) => void;
}

/**
 * Hook to encapsulate the wiring logic for the EditOccasion page.
 * Handles parameter extraction from the URL and fetching the existing occasion if applicable.
 */
export function useEditOccasionPage(): UseEditOccasionPageReturn {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();

  const occasionId = searchParams.get('occasionId');
  const returnTo = searchParams.get('returnTo');

  const { data: existingOccasion, loading } = useFetchResource<Occasion | null>(
    async () => {
      // The read (refactor plan step 5.3, slice 4) travels the 5-table product API:
      // the occasion is the `kind=occasion` row resolved from its legacy id, narrowed
      // to the legacy shape by `toOccasion`. The save flow (in `useOccasionForm`)
      // still travels the legacy endpoint — the write path moves in Phase 6.
      if (!occasionId) return null;
      const row = await products.getProductByLegacyId(occasionId, 'occasion');
      if (!row) return null;
      // The subject badge resolves against the `kind=subject` rows; a failure here
      // is non-fatal (subjectId degrades to undefined — the adapter's own rule).
      const subjectPage = await products
        .getProducts('subject', undefined, 0, 100)
        .catch(() => null);
      return toOccasion(row, subjectPage?.items ?? []);
    },
    [occasionId],
    { enabled: occasionId != null },
  );

  return {
    existingOccasion: existingOccasion ?? null,
    loading,
    returnTo,
    initialStart: searchParams.get('start') ?? undefined,
    initialEnd: searchParams.get('end') ?? undefined,
    initialStartTime: searchParams.get('startTime') ?? undefined,
    initialEndTime: searchParams.get('endTime') ?? undefined,
    navigate,
  };
}

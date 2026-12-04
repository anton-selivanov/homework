// @vitest-environment happy-dom
/**
 * Tests for the occasion detail page controller (`useOccasionDetailPage`).
 *
 * The read (refactor plan step 5.3, slice 4) travels the 5-table product API —
 * the occasion is the `kind=occasion` row resolved from its legacy id, narrowed
 * to the legacy `Occasion` shape by the `utils/mapping/` adapter — while the
 * delete still travels the legacy endpoint (the write path moves in Phase 6).
 * `useFetchResource` + `useConfirmDelete` run REAL; only the api adapters are
 * mocked. The hook reads its id from the query string, so it's rendered inside a
 * `MemoryRouter` seeded with `?occasionId=9`.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { occasion } from '../../api/occasion';
import { products } from '../../api/products';
import { useOccasionDetailPage } from './useOccasionDetailPage';
import type { Occasion, PagedResponse, Product } from '../../types';

vi.mock('../../api/products', () => ({
  products: {
    getProductByLegacyId: vi.fn(),
    getProducts: vi.fn(),
  },
}));

vi.mock('../../api/occasion', () => ({
  occasion: {
    deleteOccasion: vi.fn(),
  },
}));

const SUBJECT_UUID = '11111111-1111-4111-8111-111111111111';

const occasionRow: Product = {
  id: '99999999-9999-4999-8999-999999999999',
  kinds: ['occasion'],
  name: 'Lab',
  body: '',
  authors: [1],
  subjects: [SUBJECT_UUID],
  references: null,
  specs: {
    start: '2026-07-12T09:00:00',
    end: '2026-07-14T18:00:00',
    color: undefined,
    location: 'Room 3',
  },
  legacyId: '9',
  created: '2026-01-01T00:00:00Z',
  updated: '2026-01-01T00:00:00Z',
};

const subjectRow: Product = {
  id: SUBJECT_UUID,
  kinds: ['subject'],
  name: 'Home',
  body: null,
  authors: [1],
  subjects: null,
  references: null,
  specs: { color: '#f59e0b', order: 1, parent: false },
  legacyId: '5',
  created: '2025-12-31T00:00:00Z',
  updated: '2025-12-31T00:00:00Z',
};

const subjectPage: PagedResponse<Product> = {
  items: [subjectRow],
  page: 0,
  size: 100,
  total: 1,
  hasMore: false,
};

const expectedOccasion: Occasion = {
  id: '9', // the legacy bridge id — the page navigates and deletes by it
  title: 'Lab',
  description: '',
  location: 'Room 3',
  startAt: '2026-07-12T09:00:00',
  endAt: '2026-07-14T18:00:00',
  color: undefined,
  subjectId: '5', // the subject's legacy id, resolved against the subject rows
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-01T00:00:00Z',
};

const getProductByLegacyId = products.getProductByLegacyId as unknown as ReturnType<typeof vi.fn>;
const getProducts = products.getProducts as unknown as ReturnType<typeof vi.fn>;
const deleteOccasion = occasion.deleteOccasion as unknown as ReturnType<typeof vi.fn>;

beforeEach(() => {
  vi.clearAllMocks();
  getProductByLegacyId.mockResolvedValue(occasionRow);
  getProducts.mockResolvedValue(subjectPage);
  deleteOccasion.mockResolvedValue(undefined);
});

const wrapper = ({ children }: { children: ReactNode }) => (
  <MemoryRouter initialEntries={['/schedule/occasion?occasionId=9']}>{children}</MemoryRouter>
);

async function setup() {
  const view = renderHook(() => useOccasionDetailPage(), { wrapper });
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('useOccasionDetailPage', () => {
  it('loads the occasion by its legacy id from the query string', async () => {
    const { result } = await setup();
    expect(getProductByLegacyId).toHaveBeenCalledWith('9', 'occasion');
    expect(getProducts).toHaveBeenCalledWith('subject', undefined, 0, 100);
    expect(result.current.occasion).toEqual(expectedOccasion);
    expect(result.current.occasionId).toBe('9');
  });

  it('resolves to no occasion when the legacy id is unmapped (404)', async () => {
    getProductByLegacyId.mockResolvedValue(undefined);
    const { result } = await setup();
    expect(result.current.occasion).toBeNull();
  });

  it('keeps the occasion when the subject fetch fails (subjectId degrades)', async () => {
    getProducts.mockRejectedValue(new Error('no subjects'));
    const { result } = await setup();
    expect(result.current.occasion?.id).toBe('9');
    expect(result.current.occasion?.subjectId).toBeUndefined();
  });

  it('opens the delete dialog and deletes the occasion on confirm', async () => {
    const { result } = await setup();
    act(() => result.current.requestDelete());
    expect(result.current.deleteOpen).toBe(true);
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(deleteOccasion).toHaveBeenCalledWith('9');
    expect(result.current.deleteOpen).toBe(false);
  });

  it('reports a delete error when the delete fails', async () => {
    deleteOccasion.mockRejectedValue(new Error('nope'));
    const { result } = await setup();
    act(() => result.current.requestDelete());
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    await waitFor(() => expect(result.current.deleteError).toBeTruthy());
  });

  it('cancelling the dialog does not delete', async () => {
    const { result } = await setup();
    act(() => result.current.requestDelete());
    expect(result.current.deleteOpen).toBe(true);
    act(() => result.current.cancelDelete());
    expect(result.current.deleteOpen).toBe(false);
    expect(deleteOccasion).not.toHaveBeenCalled();
  });
});

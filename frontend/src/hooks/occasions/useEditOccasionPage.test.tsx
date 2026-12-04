// @vitest-environment happy-dom
/**
 * Tests for the occasion edit page controller (`useEditOccasionPage`).
 *
 * The read (refactor plan step 5.3, slice 4) travels the 5-table product API —
 * the occasion is the `kind=occasion` row resolved from its legacy id, narrowed
 * to the legacy `Occasion` shape by the `utils/mapping/` adapter — while
 * the save flow (`useOccasionForm`) still travels the legacy endpoint (the write
 * path moves in Phase 6). `useFetchResource` runs REAL; only the api adapters
 * are mocked. The hook reads the occasion id from the query string, so it's
 * rendered inside a `MemoryRouter` seeded with `?occasionId=9`.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { products } from '../../api/products';
import { useEditOccasionPage } from './useEditOccasionPage';
import type { Occasion, PagedResponse, Product } from '../../types';

vi.mock('../../api/products', () => ({
  products: {
    getProductByLegacyId: vi.fn(),
    getProducts: vi.fn(),
  },
}));

const SUBJECT_UUID = '11111111-1111-4111-8111-111111111111';

const occasionRow: Product = {
  id: '99999999-9999-4999-8999-999999999999',
  kinds: ['occasion'],
  name: 'Lab',
  body: 'Bring the microscope.',
  authors: [1],
  subjects: [SUBJECT_UUID],
  references: null,
  specs: {
    start: '2026-07-12T09:00:00',
    end: '2026-07-14T18:00:00',
    color: '#4a90d9',
    location: 'Room 3',
  },
  legacyId: '9',
  created: '2026-01-01T00:00:00Z',
  updated: '2026-01-02T00:00:00Z',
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
  id: '9', // the legacy bridge id — the form saves by it
  title: 'Lab',
  description: 'Bring the microscope.',
  location: 'Room 3',
  startAt: '2026-07-12T09:00:00',
  endAt: '2026-07-14T18:00:00',
  color: '#4a90d9',
  subjectId: '5', // the subject's legacy id, resolved against the subject rows
  createdAt: '2026-01-01T00:00:00Z',
  updatedAt: '2026-01-02T00:00:00Z',
};

const getProductByLegacyId = products.getProductByLegacyId as unknown as ReturnType<typeof vi.fn>;
const getProducts = products.getProducts as unknown as ReturnType<typeof vi.fn>;

beforeEach(() => {
  vi.clearAllMocks();
  getProductByLegacyId.mockResolvedValue(occasionRow);
  getProducts.mockResolvedValue(subjectPage);
});

const wrapper = ({ children }: { children: ReactNode }) => (
  <MemoryRouter initialEntries={['/edit-occasion?occasionId=9&returnTo=%2Fschedule']}>
    {children}
  </MemoryRouter>
);

async function setup() {
  const view = renderHook(() => useEditOccasionPage(), { wrapper });
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('useEditOccasionPage', () => {
  it('loads the existing occasion by its legacy id from the query string', async () => {
    const { result } = await setup();
    expect(getProductByLegacyId).toHaveBeenCalledWith('9', 'occasion');
    expect(getProducts).toHaveBeenCalledWith('subject', undefined, 0, 100);
    expect(result.current.existingOccasion).toEqual(expectedOccasion);
    expect(result.current.returnTo).toBe('/schedule');
  });

  it('resolves to no existing occasion when the legacy id is unmapped (404)', async () => {
    getProductByLegacyId.mockResolvedValue(undefined);
    const { result } = await setup();
    expect(result.current.existingOccasion).toBeNull();
  });

  it('does not fetch when the occasion id is missing', async () => {
    const noId = ({ children }: { children: ReactNode }) => (
      <MemoryRouter initialEntries={['/edit-occasion?start=2026-07-12']}>{children}</MemoryRouter>
    );
    const view = renderHook(() => useEditOccasionPage(), { wrapper: noId });
    await waitFor(() => expect(view.result.current.loading).toBe(false));
    expect(view.result.current.existingOccasion).toBeNull();
    expect(getProductByLegacyId).not.toHaveBeenCalled();
  });

  it('fetches for any non-empty occasion id (the server decides validity)', async () => {
    const anyId = ({ children }: { children: ReactNode }) => (
      <MemoryRouter initialEntries={['/edit-occasion?occasionId=abc']}>{children}</MemoryRouter>
    );
    const view = renderHook(() => useEditOccasionPage(), { wrapper: anyId });
    await waitFor(() => expect(view.result.current.loading).toBe(false));
    expect(getProductByLegacyId).toHaveBeenCalledWith('abc', 'occasion');
    expect(view.result.current.existingOccasion).toEqual(expectedOccasion);
  });
});

// @vitest-environment happy-dom
/**
 * Tests for the `?parent=kind:id` pre-fill controller (`useParentPrefill`).
 *
 * The post parent (refactor plan step 6.1, slice 2 — the re-point of the
 * write-path's supporting read) travels the 5-table product API — the row is
 * the `kind=post` product resolved from its legacy id, narrowed to the legacy
 * `Post` shape by the `utils/mapping/` adapter — while the errand and
 * occasion parents keep their legacy endpoints until their own domains' slices
 * re-point them. `useFetchResource` runs REAL; only the api adapters are
 * mocked. The hook takes the `URLSearchParams` as an argument, so no router is
 * needed.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, waitFor } from '@testing-library/react';
import { errands } from '../../api/errands';
import { occasion as occasionApi } from '../../api/occasion';
import { products } from '../../api/products';
import { useParentPrefill } from './useParentPrefill';
import type { PagedResponse, Product } from '../../types';

vi.mock('../../api/errands', () => ({
  errands: { getErrandById: vi.fn() },
}));

vi.mock('../../api/occasion', () => ({
  occasion: { getOccasionById: vi.fn() },
}));

vi.mock('../../api/products', () => ({
  products: {
    getProductByLegacyId: vi.fn(),
    getProducts: vi.fn(),
  },
}));

const SUBJECT_UUID = '11111111-1111-4111-8111-111111111111';

const postRow: Product = {
  id: '99999999-9999-4999-8999-999999999999',
  kinds: ['post'],
  name: 'The parent post',
  body: 'Some content.',
  authors: [1],
  subjects: [SUBJECT_UUID],
  references: null,
  specs: {},
  legacyId: '42',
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

const errandByIdFn = errands.getErrandById as unknown as ReturnType<typeof vi.fn>;
const occasionByIdFn = occasionApi.getOccasionById as unknown as ReturnType<typeof vi.fn>;
const byLegacyIdFn = products.getProductByLegacyId as unknown as ReturnType<typeof vi.fn>;
const getProductsFn = products.getProducts as unknown as ReturnType<typeof vi.fn>;

beforeEach(() => {
  vi.clearAllMocks();
  byLegacyIdFn.mockResolvedValue(postRow);
  getProductsFn.mockResolvedValue(subjectPage);
  errandByIdFn.mockResolvedValue({ id: 5, title: 'Morning reading', subjectId: '3' });
  occasionByIdFn.mockResolvedValue({ id: 9, title: 'Lab', subjectId: '5' });
});

async function setup(query: string, editable = true) {
  const view = renderHook(() => useParentPrefill(new URLSearchParams(query), editable));
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('useParentPrefill — post parent (slice 2: the product API)', () => {
  it('loads the parent post by its legacy id and derives the editor defaults', async () => {
    const { result } = await setup('parent=post:42');
    expect(byLegacyIdFn).toHaveBeenCalledWith('42', 'post');
    expect(getProductsFn).toHaveBeenCalledWith('subject', undefined, 0, 100);
    expect(errandByIdFn).not.toHaveBeenCalled();
    expect(occasionByIdFn).not.toHaveBeenCalled();
    expect(result.current.parent).toEqual({ kind: 'post', id: '42' });
    expect(result.current.parentEntity?.title).toBe('The parent post');
    // The subject badge re-binds through the legacy bridge against the subject rows.
    expect(result.current.defaultSubjectId).toBe('5');
    expect(result.current.defaultTitle).toBe('Re: The parent post');
    expect(result.current.initialContent).toContain('[Re](/posts/42)');
  });

  it('resolves to no parent when the legacy id is unmapped (404)', async () => {
    byLegacyIdFn.mockResolvedValue(undefined);
    const { result } = await setup('parent=post:999');
    expect(result.current.hasParent).toBe(true);
    expect(result.current.parentEntity).toBeNull();
    expect(result.current.defaultTitle).toBe('Comment');
    // The `[Re]` first line is derived from the param, not the fetch.
    expect(result.current.initialContent).toContain('[Re](/posts/999)');
  });

  it('keeps a comment parent (the toggles stay open for the single-row read)', async () => {
    byLegacyIdFn.mockResolvedValue({ ...postRow, body: '[Re](/errands/5)\n\nReply text.' });
    const { result } = await setup('parent=post:42');
    expect(result.current.parentEntity?.title).toBe('The parent post');
  });

  it('degrades the subject when the subject rows fail to load (non-fatal)', async () => {
    getProductsFn.mockRejectedValue(new Error('down'));
    const { result } = await setup('parent=post:42');
    expect(result.current.parentEntity?.title).toBe('The parent post');
    expect(result.current.defaultSubjectId ?? 0).toBe(0);
  });
});
describe('useParentPrefill — errand / occasion parents (legacy endpoints until their slices)', () => {
  it('loads the errand parent through the legacy errand endpoint', async () => {
    const { result } = await setup('parent=errand:5');
    expect(errandByIdFn).toHaveBeenCalledWith('5');
    expect(byLegacyIdFn).not.toHaveBeenCalled();
    expect(result.current.parentEntity?.title).toBe('Morning reading');
    expect(result.current.defaultSubjectId).toBe('3');
    expect(result.current.defaultTitle).toBe('Re: Morning reading');
    expect(result.current.initialContent).toContain('[Re](/errands/5)');
  });

  it('loads the occasion parent through the legacy occasion endpoint', async () => {
    const { result } = await setup('parent=occasion:9');
    expect(occasionByIdFn).toHaveBeenCalledWith('9');
    expect(byLegacyIdFn).not.toHaveBeenCalled();
    expect(result.current.parentEntity?.title).toBe('Lab');
    expect(result.current.defaultTitle).toBe('Re: Lab');
  });
});

describe('useParentPrefill — gates', () => {
  it('does not fetch when the param is absent', async () => {
    const { result } = await setup('habitErrand=5');
    expect(result.current.hasParent).toBe(false);
    expect(byLegacyIdFn).not.toHaveBeenCalled();
    expect(errandByIdFn).not.toHaveBeenCalled();
    expect(occasionByIdFn).not.toHaveBeenCalled();
  });

  it('does not fetch for a non-editable viewer', async () => {
    const { result } = await setup('parent=post:42', false);
    expect(result.current.hasParent).toBe(true);
    expect(result.current.parentEntity).toBeNull();
    expect(byLegacyIdFn).not.toHaveBeenCalled();
  });
});

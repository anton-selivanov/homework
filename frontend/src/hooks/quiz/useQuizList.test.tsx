// @vitest-environment happy-dom
/**
 * Tests for the quiz list page controller (`useQuizList`).
 *
 * `useFetchResource` runs REAL (we want to exercise its load/refetch wiring); only the
 * `../../api/products` and `../../api/quiz` adapters are mocked so we control the
 * network. The reads travel the product API (the quiz + subject kind rows) and the
 * delete still travels the legacy endpoint (the id comes from the adapter's bridge).
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import { quiz } from '../../api/quiz';
import { products } from '../../api/products';
import { useQuizList } from './useQuizList';
import type { PagedResponse, Product, Quiz, Subject } from '../../types';

const SUBJECT_UUID = '11111111-1111-4111-8111-111111111111';

/** One legacy row, as the product API serves it (with the `legacyId` bridge). */
const quizRow: Product = {
  id: '22222222-2222-4222-8222-222222222222',
  kinds: ['quiz'],
  name: 'Alpha bank',
  body: null,
  authors: [1],
  subjects: [SUBJECT_UUID],
  references: {
    members: [
      { id: '33333333-3333-4333-8333-333333333333', order: 1 },
      { id: '44444444-4444-4444-8444-444444444444', order: 2 },
    ],
  },
  specs: {},
  legacyId: '7',
  created: '2026-01-01T00:00:00Z',
  updated: '2026-01-01T00:00:00Z',
};

const subjectRow: Product = {
  id: SUBJECT_UUID,
  kinds: ['subject'],
  name: 'Physics',
  body: null,
  authors: [1],
  subjects: null,
  references: null,
  specs: { color: '#f59e0b', order: 1, parent: false },
  legacyId: '5',
  created: '2025-12-31T00:00:00Z',
  updated: '2025-12-31T00:00:00Z',
};

/** The page the list should render once the adapter narrows the raw rows. */
const quizzes: Quiz[] = [
  { id: '7', title: 'Alpha bank', subjectId: '5', subjectName: 'Physics', questionCount: 2 },
];
const subjectList: Subject[] = [
  { id: '5', name: 'Physics', color: '#f59e0b', orderNumber: 1, parent: false },
];

const quizPage: PagedResponse<Product> = {
  items: [quizRow],
  page: 0,
  size: 100,
  total: 1,
  hasMore: false,
};
const subjectPage: PagedResponse<Product> = {
  items: [subjectRow],
  page: 0,
  size: 100,
  total: 1,
  hasMore: false,
};

vi.mock('../../api/products', () => ({
  products: {
    getProducts: vi.fn(async (kind: string) => (kind === 'quiz' ? quizPage : subjectPage)),
  },
}));

vi.mock('../../api/quiz', () => ({
  quiz: {
    deleteQuiz: vi.fn(),
  },
}));

const getProducts = products.getProducts as unknown as ReturnType<typeof vi.fn>;
const deleteQuiz = quiz.deleteQuiz as unknown as ReturnType<typeof vi.fn>;

beforeEach(() => {
  vi.clearAllMocks();
  deleteQuiz.mockResolvedValue(undefined);
});

describe('useQuizList', () => {
  it('reads the quiz + subject product rows and renders the legacy shapes', async () => {
    const { result } = renderHook(() => useQuizList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    // the list reads are the two kind-filtered product pages
    expect(getProducts).toHaveBeenCalledWith('quiz', undefined, 0, 100);
    expect(getProducts).toHaveBeenCalledWith('subject', undefined, 0, 100);
    // the adapter narrows the raw rows (title, members → count, subject badge, bridge ids)
    expect(result.current.quizzes).toEqual(quizzes);
    expect(result.current.subjects).toEqual(subjectList);
    expect(result.current.loadError).toBeNull();
  });

  it('surfaces a load error without throwing', async () => {
    getProducts.mockRejectedValueOnce(new Error('boom'));
    const { result } = renderHook(() => useQuizList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.loadError).toBeInstanceOf(Error);
    expect(result.current.quizzes).toEqual([]);
  });

  it('deletes the confirmed quiz by its legacy id, clears the dialog, and refetches', async () => {
    const { result } = renderHook(() => useQuizList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(getProducts).toHaveBeenCalledTimes(2); // the two kind pages

    act(() => result.current.setDeleteTarget(quizzes[0]));
    expect(result.current.deleteTarget).toBe(quizzes[0]);

    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(deleteQuiz).toHaveBeenCalledWith('7'); // the bridge id, not the product uuid
    expect(result.current.deleteTarget).toBeNull();
    expect(result.current.deleting).toBe(false);
    expect(getProducts).toHaveBeenCalledTimes(3); // refetch after delete
  });

  it('keeps the confirm open and reports an error when delete fails', async () => {
    deleteQuiz.mockRejectedValue(new Error('nope'));
    const { result } = renderHook(() => useQuizList());
    await waitFor(() => expect(result.current.loading).toBe(false));

    act(() => result.current.setDeleteTarget(quizzes[0]));
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(result.current.deleteTarget).toBe(quizzes[0]);
    expect(result.current.deleteError).toBeTruthy();
  });
});

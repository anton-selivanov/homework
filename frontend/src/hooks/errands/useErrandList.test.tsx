// @vitest-environment happy-dom
/**
 * Tests for the errand list page controller (`useErrandList`) — re-pointed at the
 * 5-table assignment API (refactor plan step 5.3, slice 5).
 *
 * Loads assignment rows (the tickets) + the post-base and subject product rows +
 * staff, maps them to the legacy `Errand` shape the page renders, and owns the
 * inline "create" toggle, the author/assignee filters, the per-person counts, the
 * archived bucket, and the due-date sort. `useFetchResource` runs REAL; only the
 * api modules and the session/settings/user contexts are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import { assignments as assignmentsApi } from '../../api/assignments';
import { products as productsApi } from '../../api/products';
import { users } from '../../api/users';
import { getUserId } from '../../api/session';
import { useErrandList } from './useErrandList';
import type { Assignment, Product, UserRef } from '../../types';

vi.mock('../../api/errands', () => ({
  errands: { archiveErrand: vi.fn(), unarchiveErrand: vi.fn() },
}));

vi.mock('../../api/assignments', () => ({
  assignments: { getAssignments: vi.fn(), getAssignmentById: vi.fn() },
}));

vi.mock('../../api/products', () => ({
  products: { getProducts: vi.fn(), getProductById: vi.fn(), getProductByLegacyId: vi.fn() },
}));

vi.mock('../../api/users', () => ({
  users: { getStaffUsers: vi.fn() },
}));

vi.mock('../../api/session', () => ({
  getUserId: vi.fn(() => null),
}));

// The controller reads the current user (via `useUser`) for the archive
// permission check. Provide a fixed EDITOR so the context hook resolves
// without a real provider.
vi.mock('../../context/UserContext', () => ({
  useUser: () => ({
    user: { id: 9, username: 'Carol', role: 'EDITOR' },
    role: 'EDITOR',
    onLogout: () => {},
    login: async () => {},
  }),
}));

// The list's page size comes from the shared settings (infinite-scroll window).
vi.mock('../../context/SettingsContext', () => ({
  useSettings: () => ({
    settings: { pageSize: 10 },
    isParent: false,
    saveSettings: async () => {},
  }),
}));

const paged = <T,>(items: T[]) => ({
  items,
  page: 0,
  size: 100,
  total: items.length,
  hasMore: false,
});

function makeAssignment(id: string, extra: Partial<Assignment> = {}): Assignment {
  return {
    id,
    kinds: ['task-do'],
    name: `Errand ${id}`,
    authors: [7],
    assignee: 9,
    created: '2024-01-01T00:00:00Z',
    updated: '2024-01-01T00:00:00Z',
    ...extra,
  };
}

const staff: UserRef[] = [
  { id: 7, username: 'alice', role: 'ADMIN' },
  { id: 9, username: 'Carol', role: 'EDITOR' },
];

// The errands' post base products (their `legacyId` is the errand id — the bridge
// `toErrands` resolves the description + subject filing against).
const postRows: Product[] = [
  {
    id: 'p1',
    kinds: ['post'],
    name: 'Errand 1',
    body: 'desc one',
    subjects: ['s1'],
    legacyId: '1',
    created: '2024-01-01T00:00:00Z',
    updated: '2024-01-01T00:00:00Z',
  },
  {
    id: 'p2',
    kinds: ['post'],
    name: 'Errand 2',
    body: 'desc two',
    subjects: ['s1'],
    legacyId: '2',
    created: '2024-01-01T00:00:00Z',
    updated: '2024-01-01T00:00:00Z',
  },
];

const subjectRows: Product[] = [
  {
    id: 's1',
    kinds: ['subject'],
    name: 'Math',
    specs: { color: '#3b82f6' },
    legacyId: '3',
    created: '2024-01-01T00:00:00Z',
    updated: '2024-01-01T00:00:00Z',
  },
];

const list: Assignment[] = [
  makeAssignment('a1', { legacyId: '1', specs: { due: '2024-03-01' }, assignee: 9 }),
  makeAssignment('a2', { legacyId: '2', specs: { due: '2024-01-15' }, assignee: 7 }),
];

const listFn = assignmentsApi.getAssignments as unknown as ReturnType<typeof vi.fn>;
const productsFn = productsApi.getProducts as unknown as ReturnType<typeof vi.fn>;
const staffFn = users.getStaffUsers as unknown as ReturnType<typeof vi.fn>;
const userIdFn = getUserId as unknown as ReturnType<typeof vi.fn>;

beforeEach(() => {
  vi.clearAllMocks();
  userIdFn.mockReturnValue(null);
  listFn.mockResolvedValue(paged(list));
  staffFn.mockResolvedValue(staff);
  productsFn.mockImplementation((kind?: string) =>
    kind === 'subject' ? Promise.resolve(paged(subjectRows)) : Promise.resolve(paged(postRows)),
  );
});

describe('useErrandList', () => {
  it('maps the assignment rows to the legacy errand cards, sorted by due date ascending', async () => {
    const { result } = renderHook(() => useErrandList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    // due 2024-01-15 (a2) before 2024-03-01 (a1)
    expect(result.current.errands.map((e) => e.id)).toEqual(['2', '1']);
    // The bridge: the legacy id the page navigates by, the kind from the obligation,
    // the description + subject badge from the post base product + subject rows,
    // and the staff names from the owner/assignee ids.
    const card = result.current.errands.find((e) => e.id === '1')!;
    expect(card).toMatchObject({
      id: '1',
      title: 'Errand a1',
      kind: 'SIMPLE',
      description: 'desc one',
      subjectId: '3',
      subjectName: 'Math',
      ownerId: 7,
      ownerName: 'alice',
      assigneeId: 9,
      assigneeName: 'Carol',
      dueAt: '2024-03-01',
      isRecurring: false,
      archivedAt: undefined,
    });
    // The subject badges the cards color with come from the subject product rows.
    expect(result.current.subjects).toEqual([
      { id: '3', name: 'Math', color: '#3b82f6', orderNumber: undefined, parent: undefined },
    ]);
  });

  it('maps the obligation kind, recurrence and the archived bucket from specs', async () => {
    listFn.mockResolvedValue(
      paged([
        makeAssignment('h1', {
          kinds: ['habit'],
          specs: { due: '2024-05-01', recurrence: { rrule: 'weekly' }, archivedAt: '2024-02-01' },
        }),
        makeAssignment('q1', {
          kinds: ['quiz-take'],
          specs: { due: '2024-04-01' },
        }),
      ]),
    );
    const { result } = renderHook(() => useErrandList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    // Default view: the active set only (the archived habit is hidden).
    expect(result.current.errands.map((e) => e.title)).toEqual(['Errand q1']);
    expect(result.current.errands[0].kind).toBe('QUIZ');
    // The archived bucket: only the stamped row, with its archive stamp carried over.
    act(() => result.current.setShowArchived(true));
    expect(result.current.errands.map((e) => e.title)).toEqual(['Errand h1']);
    expect(result.current.errands[0]).toMatchObject({
      kind: 'HABIT',
      isRecurring: true,
      recurrenceRule: 'weekly',
      archivedAt: '2024-02-01',
    });
  });

  it('filters by author and clears back to the full list', async () => {
    const { result } = renderHook(() => useErrandList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    act(() => result.current.setOwnerFilter(9));
    expect(result.current.errands).toEqual([]);
    act(() => result.current.setOwnerFilter(7));
    expect(result.current.errands.map((e) => e.id).sort()).toEqual(['1', '2']);
  });

  it('filters by assignee and clears back to the full list', async () => {
    const { result } = renderHook(() => useErrandList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    act(() => result.current.setAssigneeFilter(9));
    expect(result.current.errands.map((e) => e.id)).toEqual(['1']);
    act(() => result.current.setAssigneeFilter(null));
    expect(result.current.errands).toHaveLength(2);
  });

  it('defaults the assignee filter to the signed-in user (my errands first)', async () => {
    // Simulate a signed-in session (Carol, id 9) — the list must open on
    // the errands assigned to him without the user touching any filter.
    userIdFn.mockReturnValue(9);
    const { result } = renderHook(() => useErrandList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.assigneeFilter).toBe(9);
    expect(result.current.errands.map((e) => e.id)).toEqual(['1']);
    // ...and picking "All" (null) still reverts to the full list.
    act(() => result.current.setAssigneeFilter(null));
    expect(result.current.errands).toHaveLength(2);
  });

  it('resetFilters restores the default view (all authors, my errands), not "All"', async () => {
    userIdFn.mockReturnValue(9);
    const { result } = renderHook(() => useErrandList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    // Opens on the default: all authors, assigned to me.
    expect(result.current.ownerFilter).toBeNull();
    expect(result.current.assigneeFilter).toBe(9);
    expect(result.current.filtersAtDefault).toBe(true);
    // Drift off-default (assignee → All, author → someone else).
    act(() => {
      result.current.setAssigneeFilter(null);
      result.current.setOwnerFilter(7);
    });
    expect(result.current.filtersAtDefault).toBe(false);
    // Reset restores the default — assignee back to me, NOT "All".
    act(() => result.current.resetFilters());
    expect(result.current.ownerFilter).toBeNull();
    expect(result.current.assigneeFilter).toBe(9);
    expect(result.current.filtersAtDefault).toBe(true);
  });

  it('filters author AND assignee together', async () => {
    const { result } = renderHook(() => useErrandList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    act(() => result.current.setOwnerFilter(7));
    act(() => result.current.setAssigneeFilter(7));
    expect(result.current.errands.map((e) => e.id)).toEqual(['2']);
  });

  it('sorts due dates ascending with no-due-date last (ties newest first)', async () => {
    listFn.mockResolvedValue(
      paged([
        makeAssignment('a1', { specs: { due: '2024-05-01' }, created: '2024-01-01T00:00:00Z' }),
        makeAssignment('a2', { specs: { due: '2024-02-01' }, created: '2024-01-02T00:00:00Z' }),
        makeAssignment('a3', { created: '2024-01-03T00:00:00Z' }),
        makeAssignment('a4', { specs: { due: '2024-02-01' }, created: '2024-01-04T00:00:00Z' }),
      ]),
    );
    const { result } = renderHook(() => useErrandList());
    await waitFor(() => expect(result.current.loading).toBe(false));
    // earliest due first (a2/a4), same-due tie newest-first (a4 before a2), then later due (a1), no-due last (a3)
    expect(result.current.errands.map((e) => e.title)).toEqual([
      'Errand a4',
      'Errand a2',
      'Errand a1',
      'Errand a3',
    ]);
  });
});

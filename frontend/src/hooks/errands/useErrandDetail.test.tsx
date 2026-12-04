// @vitest-environment happy-dom
/**
 * Tests for the errand detail page controller (`useErrandDetail`) — the re-point of
 * the detail read off the 5-table model (refactor plan step 5.3, slice 6).
 *
 * Covers: loading the errand from the assignment + product + record reads (adapted by
 * `toErrandDetail` — the task checklist's done/proof states coming from the `state`
 * record), the not-found path, the SIMPLE task actions (toggle / add / remove) incl.
 * validation, and the delete flow (confirm → delete → navigate back).
 * `useFetchResource` / `useActionError` / `useConfirmDelete` run REAL; only the API
 * modules are mocked (the 5-table reads + the still-legacy writes).
 *
 * The inline edit form is tested separately in `useErrandForm.test.tsx` (this
 * controller no longer owns it — the page composes `useErrandForm` directly).
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { FormEvent } from 'react';
import { errands } from '../../api/errands';
import { assignments } from '../../api/assignments';
import { products } from '../../api/products';
import { records } from '../../api/records';
import { users } from '../../api/users';
import { useErrandDetail } from './useErrandDetail';
import type { Assignment, PagedResponse, Product, RecordRow } from '../../types';

vi.mock('../../api/errands', () => ({
  errands: {
    toggleTask: vi.fn(),
    addTask: vi.fn(),
    deleteTask: vi.fn(),
    deleteErrand: vi.fn(),
    archiveErrand: vi.fn(),
    unarchiveErrand: vi.fn(),
  },
}));

vi.mock('../../api/assignments', () => ({
  assignments: {
    getAssignmentByLegacyId: vi.fn(),
  },
}));

vi.mock('../../api/products', () => ({
  products: {
    getProducts: vi.fn(),
  },
}));

vi.mock('../../api/records', () => ({
  records: {
    getRecords: vi.fn(),
  },
}));

vi.mock('../../api/users', () => ({
  users: {
    getStaffUsers: vi.fn(),
  },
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

// --- The 5-table read surface (a SIMPLE errand: ticket + base + tasks + one state fact) ---

const assignment: Assignment = {
  id: 'a-11',
  legacyId: '11',
  kinds: ['task-do'],
  name: 'Groceries',
  authors: [7],
  assignee: 9,
  created: '2024-01-01T00:00:00Z',
  updated: '2024-01-01T00:00:00Z',
};

const basePost: Product = {
  id: 'p-base',
  kinds: ['post'],
  name: 'Groceries',
  body: 'Buy things',
  subjects: ['s-math'],
  legacyId: '11',
  created: '2024-01-01T00:00:00Z',
  updated: '2024-01-01T00:00:00Z',
};

const subject: Product = {
  id: 's-math',
  kinds: ['subject'],
  name: 'Math',
  legacyId: '3',
  created: '2024-01-01T00:00:00Z',
  updated: '2024-01-01T00:00:00Z',
};

const milk: Product = {
  id: 't-21',
  kinds: ['task'],
  name: 'Milk',
  specs: { weight: 1, order: 1 },
  references: ['p-base'],
  legacyId: '21',
  created: '2024-01-01T00:00:00Z',
  updated: '2024-01-01T00:00:00Z',
};

const eggs: Product = {
  id: 't-22',
  kinds: ['task'],
  name: 'Eggs',
  specs: { weight: 2, order: 2 },
  references: ['p-base'],
  legacyId: '22',
  created: '2024-01-01T00:00:00Z',
  updated: '2024-01-01T00:00:00Z',
};

// The checklist's current done/proof state — the newest `state` record's `answers`.
const stateRecord: RecordRow = {
  id: 'r-1',
  event: 'state',
  actor: 9,
  details: {
    answers: [
      { id: '21', done: true, proofId: '33' },
      { id: '22', done: false },
    ],
  },
  occurred: '2024-02-01T00:00:00Z',
};

const byLegacy = assignments.getAssignmentByLegacyId as unknown as ReturnType<typeof vi.fn>;
const getProducts = products.getProducts as unknown as ReturnType<typeof vi.fn>;
const getRecords = records.getRecords as unknown as ReturnType<typeof vi.fn>;
const getStaff = users.getStaffUsers as unknown as ReturnType<typeof vi.fn>;
const toggleTask = errands.toggleTask as unknown as ReturnType<typeof vi.fn>;
const addTask = errands.addTask as unknown as ReturnType<typeof vi.fn>;
const deleteTask = errands.deleteTask as unknown as ReturnType<typeof vi.fn>;
const remove = errands.deleteErrand as unknown as ReturnType<typeof vi.fn>;

const formEvent = () => ({ preventDefault() {} }) as unknown as FormEvent;

function page<T>(items: T[]): PagedResponse<T> {
  return { items, page: 0, size: 100, total: items.length, hasMore: false };
}

beforeEach(() => {
  vi.clearAllMocks();
  byLegacy.mockResolvedValue(assignment);
  getProducts.mockImplementation((kind: string) =>
    Promise.resolve(
      page(
        kind === 'post'
          ? [basePost]
          : kind === 'subject'
            ? [subject]
            : kind === 'task'
              ? [milk, eggs]
              : [],
      ),
    ),
  );
  getRecords.mockResolvedValue(page([stateRecord]));
  getStaff.mockResolvedValue([{ id: 7, username: 'alice', role: 'ADMIN' }]);
  toggleTask.mockResolvedValue(assignment);
  addTask.mockResolvedValue(assignment);
  deleteTask.mockResolvedValue(assignment);
  remove.mockResolvedValue(undefined);
});

async function setup(onNavigate: () => void = vi.fn()) {
  const view = renderHook(() => useErrandDetail({ id: '11', onNavigate }));
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('useErrandDetail', () => {
  it('loads the errand from the 5-table reads (ticket + products + facts)', async () => {
    const { result } = await setup();
    // The ticket read goes by the legacy route id (the write path still travels it).
    expect(byLegacy).toHaveBeenCalledWith('11');
    for (const kind of ['post', 'subject', 'task', 'quiz']) {
      expect(getProducts).toHaveBeenCalledWith(kind, undefined, 0, 100);
    }
    // The autofacts read is scoped to the ticket (the `assignment` filter).
    expect(getRecords).toHaveBeenCalledWith(undefined, undefined, 0, 100, 'a-11');

    const errand = result.current.errand;
    expect(result.current.notFound).toBe(false);
    expect(errand).toMatchObject({
      id: '11',
      title: 'Groceries',
      description: 'Buy things',
      kind: 'SIMPLE',
      ownerId: 7,
      ownerName: 'alice',
      assigneeId: 9,
      subjectId: '3',
      subjectName: 'Math',
      createdAt: '2024-01-01T00:00:00Z',
      updatedAt: '2024-01-01T00:00:00Z',
    });
    // The checklist: structure from the task products, state from the record.
    expect(errand?.tasks).toEqual([
      { id: '21', orderNumber: 1, text: 'Milk', done: true, weight: 1, proofId: '33' },
      { id: '22', orderNumber: 2, text: 'Eggs', done: false, weight: 2, proofId: undefined },
    ]);
    expect(errand?.progress).toBeCloseTo(1 / 3);
    expect(errand?.quiz).toBeUndefined();
    expect(errand?.habit).toBeUndefined();
  });

  it('reports notFound when the ticket is not mapped', async () => {
    byLegacy.mockResolvedValue(undefined);
    const { result } = await setup();
    expect(result.current.notFound).toBe(true);
    expect(result.current.errand).toBeNull();
  });

  it('toggles a task (done → not done) and refetches', async () => {
    const { result } = await setup();
    await act(async () => {
      await result.current.tasks.toggleTask(
        result.current.errand?.tasks[0] ?? { id: '21', text: 'Milk', done: true },
      );
    });
    expect(toggleTask).toHaveBeenCalledWith('11', '21', { done: false }); // !done
    expect(byLegacy).toHaveBeenCalledTimes(2); // refetch after toggle
  });

  it('removes a task', async () => {
    const { result } = await setup();
    await act(async () => {
      await result.current.tasks.removeTask(
        result.current.errand?.tasks[1] ?? { id: '22', text: 'Eggs', done: false },
      );
    });
    expect(deleteTask).toHaveBeenCalledWith('11', '22');
  });

  it('adds a task with trimmed text and clears the input', async () => {
    const { result } = await setup();
    act(() => result.current.tasks.setTaskText('  Buy oat milk  '));
    act(() => result.current.tasks.addTask(formEvent()));
    await waitFor(() => expect(addTask).toHaveBeenCalledTimes(1));
    expect(addTask).toHaveBeenCalledWith('11', 'Buy oat milk');
    await waitFor(() => expect(result.current.tasks.taskText).toBe(''));
  });

  it('does not add a blank task', async () => {
    const { result } = await setup();
    act(() => result.current.tasks.setTaskText('   '));
    act(() => result.current.tasks.addTask(formEvent()));
    await act(async () => {});
    expect(addTask).not.toHaveBeenCalled();
  });

  it('reports a task error when adding fails', async () => {
    addTask.mockRejectedValue(new Error('nope'));
    const { result } = await setup();
    act(() => result.current.tasks.setTaskText('Buy butter'));
    act(() => result.current.tasks.addTask(formEvent()));
    await waitFor(() => expect(result.current.tasks.taskError).toBeTruthy());
    // Input is preserved so the user can retry.
    expect(result.current.tasks.taskText).toBe('Buy butter');
  });

  it('deletes the errand and navigates back on confirm', async () => {
    const onNavigate = vi.fn();
    const { result } = await setup(onNavigate);
    act(() => result.current.requestDelete());
    expect(result.current.deleteOpen).toBe(true);
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(remove).toHaveBeenCalledWith('11');
    expect(onNavigate).toHaveBeenCalledWith('/errands');
    expect(result.current.deleteOpen).toBe(false);
  });

  it('keeps the dialog open and reports an error when delete fails', async () => {
    remove.mockRejectedValue(new Error('nope'));
    const onNavigate = vi.fn();
    const { result } = await setup(onNavigate);
    act(() => result.current.requestDelete());
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(result.current.deleteOpen).toBe(true);
    expect(result.current.deleteError).toBeTruthy();
    expect(onNavigate).not.toHaveBeenCalled();
  });
});

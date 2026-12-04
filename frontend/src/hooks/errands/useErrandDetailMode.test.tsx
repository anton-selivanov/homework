// @vitest-environment happy-dom
/**
 * Tests for the ErrandDetail page-mode controller (`useErrandDetailMode`).
 *
 * Covers the view/edit toggle (incl. save → back to view + refetch), the
 * sealed derivation (real `domain/permissions`: sealed assignee vs owner
 * preview vs self-assigned), the subject-color resolution, and the progress
 * computation (SIMPLE vs QUIZ). `useErrandDetail` / `useErrandForm` and the
 * core hooks run REAL; only the `api/` modules, `UserContext`, and `useBack`
 * are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { errands } from '../../api/errands';
import { assignments } from '../../api/assignments';
import { products } from '../../api/products';
import { records } from '../../api/records';
import { users } from '../../api/users';
import { subjects as subjectsApi } from '../../api/subjects';
import { useErrandDetailMode } from './useErrandDetailMode';
import type { Assignment, PagedResponse, Product, RecordRow } from '../../types';
import type { UsePostMediaManagerReturn } from '../posts/usePostMediaManager';
import { MediaContentProvider } from '../../context/MediaContentProvider';

const { userHolder, backFn } = vi.hoisted(() => ({
  userHolder: {
    user: { id: 9, username: 'Carol', role: 'EDITOR' },
  },
  backFn: vi.fn(),
}));

vi.mock('../../api/errands', () => ({
  errands: {
    toggleTask: vi.fn(),
    addTask: vi.fn(),
    deleteTask: vi.fn(),
    deleteErrand: vi.fn(),
    archiveErrand: vi.fn(),
    unarchiveErrand: vi.fn(),
    updateErrand: vi.fn(),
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

vi.mock('../../api/users', () => ({ users: { getStaffUsers: vi.fn() } }));
vi.mock('../../api/subjects', () => ({ subjects: { getSubjects: vi.fn() } }));

vi.mock('../../context/UserContext', () => ({
  useUser: () => ({
    user: userHolder.user,
    role: userHolder.user?.role ?? null,
    onLogout: () => {},
    login: async () => {},
  }),
}));

vi.mock('../core/useBack', () => ({ useBack: () => backFn }));

// The 5-table read surface the detail controller composes (a SIMPLE errand).
const assignment: Assignment = {
  id: 'a-11',
  legacyId: '11',
  kinds: ['task-do'],
  name: 'Groceries',
  authors: [9],
  assignee: 5,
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
  specs: { weight: 1, order: 2 },
  references: ['p-base'],
  legacyId: '22',
  created: '2024-01-01T00:00:00Z',
  updated: '2024-01-01T00:00:00Z',
};

// The checklist's done/proof state — the newest `state` record's `answers`.
const stateRecord: RecordRow = {
  id: 'r-1',
  event: 'state',
  details: {
    answers: [
      { id: '21', done: false },
      { id: '22', done: true },
    ],
  },
  occurred: '2024-02-01T00:00:00Z',
};

const byLegacy = assignments.getAssignmentByLegacyId as unknown as ReturnType<typeof vi.fn>;
const getProducts = products.getProducts as unknown as ReturnType<typeof vi.fn>;
const getRecords = records.getRecords as unknown as ReturnType<typeof vi.fn>;
const update = errands.updateErrand as unknown as ReturnType<typeof vi.fn>;

function page<T>(items: T[]): PagedResponse<T> {
  return { items, page: 0, size: 100, total: items.length, hasMore: false };
}

beforeEach(() => {
  vi.clearAllMocks();
  userHolder.user = { id: 9, username: 'Carol', role: 'EDITOR' };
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
  update.mockResolvedValue(assignment);
  (users.getStaffUsers as unknown as ReturnType<typeof vi.fn>).mockResolvedValue([
    { id: 9, username: 'Carol', role: 'EDITOR' },
    { id: 5, username: 'Anna', role: 'EDITOR' },
  ]);
  (subjectsApi.getSubjects as unknown as ReturnType<typeof vi.fn>).mockResolvedValue([
    { id: '3', name: 'Math', color: '#336699' },
  ]);
});

// A mock media manager — `useErrandForm` reads its pending/server members.
const makeMediaManager = () =>
  ({
    totalMediaCount: 0,
    pending: { items: [], uploadAll: vi.fn().mockResolvedValue('') },
    server: { reload: vi.fn() },
  }) as unknown as UsePostMediaManagerReturn;

// The edit form's description body lives in MediaContentContext.
const mediaWrapper = ({ children }: { children: ReactNode }) => (
  <MediaContentProvider>{children}</MediaContentProvider>
);

async function setup() {
  const view = renderHook(
    () =>
      useErrandDetailMode({
        id: '11',
        onNavigate: vi.fn(),
        mediaManager: makeMediaManager(),
      }),
    { wrapper: mediaWrapper },
  );
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('useErrandDetailMode', () => {
  it('opens in view mode with the inline edit form available', async () => {
    const { result } = await setup();
    expect(result.current.editing).toBe(false);
    expect(result.current.form.isEditing).toBe(true);
  });

  it('lets the owner (not the assignee) toggle the sealed preview', async () => {
    const { result } = await setup();
    expect(result.current.canPreviewSealed).toBe(true);
    act(() => result.current.setPreviewSealed(true));
    expect(result.current.sealing).toBe(true);
    expect(result.current.ownerPreviewing).toBe(true);
    expect(result.current.sealedFor).toBe('Anna');
    act(() => result.current.setPreviewSealed(false));
    expect(result.current.sealing).toBe(false);
  });
  it('seals the assignee unconditionally (the preview toggle has no effect)', async () => {
    userHolder.user = { id: 5, username: 'Anna', role: 'EDITOR' };
    const { result } = await setup();
    expect(result.current.sealing).toBe(true);
    expect(result.current.sealedFor).toBe('you');
    act(() => result.current.setPreviewSealed(true));
    expect(result.current.sealing).toBe(true);
    expect(result.current.ownerPreviewing).toBe(false);
    expect(result.current.canPreviewSealed).toBe(false);
  });

  it('does not seal a self-assigned errand (no assignee viewpoint to preview)', async () => {
    byLegacy.mockResolvedValue({ ...assignment, assignee: 9 });
    const { result } = await setup();
    expect(result.current.sealing).toBe(false);
    expect(result.current.canPreviewSealed).toBe(false);
  });

  it("resolves the subject color from the form's subjects list", async () => {
    const { result } = await setup();
    expect(result.current.subjectColor).toBe('#336699');
  });

  it('computes the progress percent + label (SIMPLE)', async () => {
    const { result } = await setup();
    expect(result.current.progressPercent).toBe(50);
    expect(result.current.progressLabel).toBe('1/2 tasks');
  });

  it('computes the progress label from the last quiz submission (QUIZ)', async () => {
    byLegacy.mockResolvedValue({
      ...assignment,
      kinds: ['quiz-take'],
      references: { quiz: ['q-2'] },
    });
    const quizRow: Product = {
      id: 'q-2',
      kinds: ['quiz'],
      name: 'Math quiz',
      references: { members: ['m1', 'm2', 'm3', 'm4'] },
      legacyId: '2',
      created: '2024-01-01T00:00:00Z',
      updated: '2024-01-01T00:00:00Z',
    };
    getProducts.mockImplementation((kind: string) =>
      Promise.resolve(page(kind === 'quiz' ? [quizRow] : [])),
    );
    getRecords.mockResolvedValue(
      page([
        {
          id: 'r-9',
          event: 'score',
          details: { score: 0.75, total: 4 },
          occurred: '2024-02-01T00:00:00Z',
        },
      ]),
    );
    const { result } = await setup();
    expect(result.current.progressLabel).toBe('3/4 questions');
  });

  it('saves the edit form, refetches, and returns to view mode', async () => {
    const { result } = await setup();
    act(() => result.current.setEditing(true));
    await act(async () => {
      result.current.form.handleSave();
    });
    expect(update).toHaveBeenCalledWith('11', expect.objectContaining({ title: 'Groceries' }));
    expect(result.current.editing).toBe(false);
    expect(byLegacy).toHaveBeenCalledTimes(2);
  });

  it('back discards unsaved edits and navigates through history', async () => {
    const { result } = await setup();
    act(() => result.current.handleBack());
    expect(backFn).toHaveBeenCalledTimes(1);
    expect(result.current.editing).toBe(false);
  });
});

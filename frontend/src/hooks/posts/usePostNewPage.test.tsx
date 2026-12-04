// @vitest-environment happy-dom
/**
 * Tests for the New Post page controller (`usePostNewPage`).
 *
 * Covers the permission gate, the subject fetch, the habit-proof deep-link
 * (defaults + the complete-then-navigate success flow, incl. the fallback when
 * completing the habit fails), and the plain create flow. `useFetchResource`
 * and `useBack` run REAL; only `react-router-dom`, `../../context/UserContext`,
 * `../../api/subjects`, and `../../api/errands` are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import { subjects as subjectsApi } from '../../api/subjects';
import { errands } from '../../api/errands';
import { usePostNewPage } from './usePostNewPage';
import type { Errand, Subject } from '../../types';

const { navigateSpy, route, roleHolder } = vi.hoisted(() => ({
  navigateSpy: vi.fn(),
  route: { params: new URLSearchParams() },
  roleHolder: { role: 'EDITOR' as string },
}));

vi.mock('react-router-dom', () => ({
  useNavigate: () => navigateSpy,
  useSearchParams: () => [route.params],
}));

vi.mock('../../context/UserContext', () => ({
  useUser: () => ({
    user: null,
    role: roleHolder.role,
    onLogout: () => {},
    login: async () => {},
  }),
}));

vi.mock('../../api/subjects', () => ({
  subjects: { getSubjects: vi.fn() },
}));

vi.mock('../../api/errands', () => ({
  errands: { getErrandById: vi.fn(), completeHabit: vi.fn() },
}));

const subjectsFn = subjectsApi.getSubjects as unknown as ReturnType<typeof vi.fn>;
const byIdFn = errands.getErrandById as unknown as ReturnType<typeof vi.fn>;
const completeHabitFn = errands.completeHabit as unknown as ReturnType<typeof vi.fn>;

const subjectList: Subject[] = [{ id: '3', name: 'Math', color: '#3b82f6' }];
const habitErrand: Errand = {
  id: '5',
  title: 'Morning reading',
  description: 'Read for 10 minutes',
  kind: 'HABIT',
  isRecurring: true,
  createdAt: '2024-01-01T00:00:00Z',
  updatedAt: '2024-01-01T00:00:00Z',
  tasks: [],
  subjectId: '3',
};

beforeEach(() => {
  vi.clearAllMocks();
  route.params = new URLSearchParams();
  roleHolder.role = 'EDITOR';
  subjectsFn.mockResolvedValue(subjectList);
  byIdFn.mockResolvedValue(habitErrand);
  completeHabitFn.mockResolvedValue(habitErrand);
});

async function setup() {
  const view = renderHook(() => usePostNewPage());
  await waitFor(() => expect(view.result.current.loading).toBe(false));
  return view;
}

describe('usePostNewPage — plain new post', () => {
  it('loads subjects and defaults to a plain "New Post"', async () => {
    const { result } = await setup();
    expect(result.current.isHabit).toBe(false);
    expect(result.current.heading).toBe('New Post');
    expect(result.current.editable).toBe(true);
    expect(result.current.subjects).toEqual(subjectList);
    expect(result.current.defaultTitle).toBeUndefined();
    expect(result.current.defaultSubjectId).toBeUndefined();
    expect(result.current.initialContent).toBe('');
  });

  it('navigates to the new post on success (home when the id is missing)', async () => {
    const { result } = await setup();
    act(() => result.current.handleSuccess('42'));
    expect(navigateSpy).toHaveBeenCalledWith('/posts/42');
    act(() => result.current.handleSuccess(null));
    expect(navigateSpy).toHaveBeenLastCalledWith('/');
  });
});

describe('usePostNewPage — habit proof', () => {
  it('pre-fills the defaults from the habit errand', async () => {
    route.params = new URLSearchParams('habitErrand=5');
    const { result } = await setup();
    expect(result.current.isHabit).toBe(true);
    expect(result.current.heading).toBe('Habit Proof');
    expect(byIdFn).toHaveBeenCalledWith('5');
    expect(result.current.defaultTitle).toMatch(/^Morning reading — /);
    expect(result.current.defaultSubjectId).toBe('3');
    expect(result.current.initialContent).toContain('[Errand](/errands/5)');
  });

  it('completes the habit and lands on the errand after creating the post', async () => {
    route.params = new URLSearchParams('habitErrand=5');
    const { result } = await setup();
    await act(async () => {
      result.current.handleSuccess('42');
    });
    expect(completeHabitFn).toHaveBeenCalledWith('5', '42');
    expect(navigateSpy).toHaveBeenLastCalledWith('/errands/5');
  });

  it('falls back to the new post when completing the habit fails', async () => {
    route.params = new URLSearchParams('habitErrand=5');
    completeHabitFn.mockRejectedValue(new Error('nope'));
    const { result } = await setup();
    await act(async () => {
      result.current.handleSuccess('42');
    });
    expect(completeHabitFn).toHaveBeenCalledWith('5', '42');
    expect(navigateSpy).toHaveBeenLastCalledWith('/posts/42');
  });
});

describe('usePostNewPage — permissions', () => {
  it('is not editable for a READER (subjects fetch skipped)', async () => {
    roleHolder.role = 'READER';
    const { result } = await setup();
    expect(result.current.editable).toBe(false);
    expect(subjectsFn).not.toHaveBeenCalled();
    expect(result.current.subjects).toEqual([]);
  });
});

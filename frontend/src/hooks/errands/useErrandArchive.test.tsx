// @vitest-environment happy-dom
/**
 * Tests for the shared errand archive slice (`useErrandArchive`) — the single
 * owner of the archive/unarchive operation, composed by both `useErrandList`
 * and `useErrandDetail`. `useActionError` runs REAL; only `../../api/errands`
 * and `../../context/UserContext` are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import { errands } from '../../api/errands';
import { useErrandArchive } from './useErrandArchive';
import type { Errand } from '../../types';

vi.mock('../../api/errands', () => ({
  errands: { archiveErrand: vi.fn(), unarchiveErrand: vi.fn() },
}));

// The signed-in user is id 9 (an EDITOR, not an ADMIN). So `canArchive` is
// true only for errands owned by id 9.
vi.mock('../../context/UserContext', () => ({
  useUser: () => ({
    user: { id: 9, username: 'Carol', role: 'EDITOR' },
    role: 'EDITOR',
    onLogout: () => {},
    login: async () => {},
  }),
}));

const archiveFn = errands.archiveErrand as unknown as ReturnType<typeof vi.fn>;
const unarchiveFn = errands.unarchiveErrand as unknown as ReturnType<typeof vi.fn>;

function makeErrand(id: string, ownerId: number, archivedAt?: string): Errand {
  return {
    id,
    title: `Errand ${id}`,
    description: '',
    kind: 'SIMPLE',
    isRecurring: false,
    createdAt: '2024-01-01T00:00:00Z',
    updatedAt: '2024-01-01T00:00:00Z',
    tasks: [],
    ownerId,
    archivedAt,
  };
}

beforeEach(() => {
  vi.clearAllMocks();
  archiveFn.mockResolvedValue(undefined);
  unarchiveFn.mockResolvedValue(undefined);
});

describe('useErrandArchive', () => {
  it('allows archiving only for the owner (a non-owner staff user is denied)', () => {
    const { result } = renderHook(() => useErrandArchive({ refetch: vi.fn() }));
    expect(result.current.canArchive(makeErrand('1', 9))).toBe(true); // owner is me (id 9)
    expect(result.current.canArchive(makeErrand('2', 7))).toBe(false); // owner is someone else
  });

  it('archives: calls the API, refetches, and invokes onDone', async () => {
    const refetch = vi.fn();
    const onDone = vi.fn();
    const { result } = renderHook(() => useErrandArchive({ refetch, onDone }));
    await act(async () => {
      await result.current.archive(makeErrand('1', 9));
    });
    expect(archiveFn).toHaveBeenCalledWith('1');
    expect(refetch).toHaveBeenCalledTimes(1);
    expect(onDone).toHaveBeenCalledTimes(1);
  });

  it('unarchives: calls the API, refetches, and invokes onDone', async () => {
    const refetch = vi.fn();
    const onDone = vi.fn();
    const { result } = renderHook(() => useErrandArchive({ refetch, onDone }));
    await act(async () => {
      await result.current.unarchive(makeErrand('1', 9, '2024-02-01T00:00:00Z'));
    });
    expect(unarchiveFn).toHaveBeenCalledWith('1');
    expect(refetch).toHaveBeenCalledTimes(1);
    expect(onDone).toHaveBeenCalledTimes(1);
  });

  it('reports an error and skips refetch/onDone when the API fails', async () => {
    archiveFn.mockRejectedValue(new Error('nope'));
    const refetch = vi.fn();
    const onDone = vi.fn();
    const { result } = renderHook(() => useErrandArchive({ refetch, onDone }));
    await act(async () => {
      await result.current.archive(makeErrand('1', 9));
    });
    expect(refetch).not.toHaveBeenCalled();
    expect(onDone).not.toHaveBeenCalled();
    expect(result.current.archiveError).toBeTruthy();
    act(() => result.current.dismissArchiveError());
    expect(result.current.archiveError).toBe('');
  });

  it('exposes the in-flight errand id and clears it on completion', async () => {
    const { result } = renderHook(() => useErrandArchive({ refetch: vi.fn() }));
    expect(result.current.archivingId).toBeNull();
    await act(async () => {
      await result.current.archive(makeErrand('1', 9));
    });
    expect(result.current.archivingId).toBeNull();
  });

  it('drops a second toggle while one is already in flight', async () => {
    let release: (v?: undefined) => void = () => {};
    archiveFn.mockReturnValue(
      new Promise((resolve) => {
        release = resolve;
      }),
    );
    const refetch = vi.fn();
    const { result } = renderHook(() => useErrandArchive({ refetch }));

    // Start the first toggle (still pending) and let React flush the in-flight id.
    act(() => {
      void result.current.archive(makeErrand('1', 9));
    });
    expect(result.current.archivingId).toBe('1');

    // A second toggle while in flight is dropped by the guard.
    act(() => {
      void result.current.archive(makeErrand('2', 9));
    });
    expect(archiveFn).toHaveBeenCalledTimes(1);

    await act(async () => {
      release();
    });
    expect(result.current.archivingId).toBeNull();
    expect(refetch).toHaveBeenCalledTimes(1);
  });
});

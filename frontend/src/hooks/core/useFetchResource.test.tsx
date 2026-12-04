// @vitest-environment happy-dom
/**
 * Tests for `useFetchResource` — the shared "run an async fetcher, expose
 * `{ data, loading, error, refetch }`" hook used by nearly every data hook.
 *
 * No API mocking is needed: we drive the hook with a hand-rolled fetcher so
 * we control resolution, failure, timing, and the `enabled`/`deps` contract.
 */
import { describe, it, expect, vi } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import { useFetchResource } from './useFetchResource';

describe('useFetchResource', () => {
  it('loads the resource, clears loading, and keeps a null error', async () => {
    const fetcher = vi.fn().mockResolvedValue({ id: 1, name: 'Alpha' });
    const { result } = renderHook(() => useFetchResource(() => fetcher(), []));

    // Starts loading.
    expect(result.current.loading).toBe(true);
    expect(result.current.data).toBeNull();

    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(fetcher).toHaveBeenCalledTimes(1);
    expect(result.current.data).toEqual({ id: 1, name: 'Alpha' });
    expect(result.current.error).toBeNull();
  });

  it('surfaces a rejected fetcher as an `error` (without throwing)', async () => {
    const fetcher = vi.fn().mockRejectedValue(new Error('network down'));
    const { result } = renderHook(() => useFetchResource(() => fetcher(), []));

    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.data).toBeNull();
    expect(result.current.error).toBeInstanceOf(Error);
    expect(result.current.error?.message).toBe('network down');
  });

  it('wraps a non-Error rejection into an Error', async () => {
    const fetcher = vi.fn().mockRejectedValue('string failure');
    const { result } = renderHook(() => useFetchResource(() => fetcher(), []));

    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.error).toBeInstanceOf(Error);
    expect(result.current.error?.message).toBe('string failure');
  });

  it('refetches on demand', async () => {
    const fetcher = vi.fn().mockResolvedValueOnce('first').mockResolvedValueOnce('second');
    const { result } = renderHook(() => useFetchResource(() => fetcher(), []));

    await waitFor(() => expect(result.current.data).toBe('first'));
    expect(fetcher).toHaveBeenCalledTimes(1);

    act(() => result.current.refetch());
    await waitFor(() => expect(result.current.data).toBe('second'));
    expect(fetcher).toHaveBeenCalledTimes(2);
  });

  it('does not fetch when `enabled` is false, and reports idle state', async () => {
    const fetcher = vi.fn().mockResolvedValue('should not run');
    const { result } = renderHook(() => useFetchResource(() => fetcher(), [], { enabled: false }));

    // Give any (mistaken) effect a tick to run.
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(fetcher).not.toHaveBeenCalled();
    expect(result.current.data).toBeNull();
    expect(result.current.error).toBeNull();
  });

  it('enables a previously-disabled fetch when `enabled` flips to true', async () => {
    const fetcher = vi.fn().mockResolvedValue('now enabled');
    const { result, rerender } = renderHook(
      ({ enabled }) => useFetchResource(() => fetcher(), [], { enabled }),
      { initialProps: { enabled: false } },
    );

    expect(fetcher).not.toHaveBeenCalled();

    rerender({ enabled: true });
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(fetcher).toHaveBeenCalledTimes(1);
    expect(result.current.data).toBe('now enabled');
  });

  it('re-runs the fetcher when a dependency changes', async () => {
    const fetcher = vi.fn().mockResolvedValueOnce('for-a').mockResolvedValueOnce('for-b');
    const { result, rerender } = renderHook(({ dep }) => useFetchResource(() => fetcher(), [dep]), {
      initialProps: { dep: 'a' },
    });

    await waitFor(() => expect(result.current.data).toBe('for-a'));

    rerender({ dep: 'b' });
    await waitFor(() => expect(result.current.data).toBe('for-b'));
    expect(fetcher).toHaveBeenCalledTimes(2);
  });

  it('discards a late result if unmounted before it resolves', async () => {
    let resolveLate!: (value: string) => void;
    const fetcher = vi.fn(
      () =>
        new Promise<string>((resolve) => {
          resolveLate = resolve;
        }),
    );
    const { unmount } = renderHook(() => useFetchResource(() => fetcher(), []));

    unmount();
    // Resolve after unmount — the hook must swallow it (aborted) and not throw.
    await act(async () => {
      resolveLate('too late');
      await Promise.resolve();
    });
  });
});

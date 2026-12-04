// @vitest-environment happy-dom
/**
 * Tests for `useActionError` — the "run an async action, surface the failure
 * as a user-friendly message" idiom (never throws; the consumer owns the
 * banner's visibility).
 */
import { describe, it, expect } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import { useActionError } from './useActionError';

describe('useActionError', () => {
  it('starts with no error', () => {
    const { result } = renderHook(() => useActionError('Save failed'));
    expect(result.current.error).toBe('');
  });

  it('resolves true on success and clears any previous error', async () => {
    const { result } = renderHook(() => useActionError('Save failed'));

    // Seed a stale error…
    await act(async () => {
      await result.current.run(async () => {
        throw new Error('boom');
      });
    });
    expect(result.current.error).toBe('boom');

    // …then a successful run must clear it and report success.
    let ok: boolean | null = null;
    await act(async () => {
      ok = await result.current.run(async () => 'done');
    });
    expect(ok).toBe(true);
    expect(result.current.error).toBe('');
  });

  it('resolves false and stores the thrown message on failure', async () => {
    const { result } = renderHook(() => useActionError('Save failed'));
    let ok: boolean | null = null;
    await act(async () => {
      ok = await result.current.run(async () => {
        throw new Error('boom');
      });
    });
    expect(ok).toBe(false);
    expect(result.current.error).toBe('boom');
  });

  it('falls back to the per-run message, else the hook default, for empty errors', async () => {
    const { result } = renderHook(() => useActionError('Default failed'));

    let ok: boolean | null = null;
    await act(async () => {
      ok = await result.current.run(async () => {
        throw new Error('');
      }, 'Run failed');
    });
    expect(ok).toBe(false);
    expect(result.current.error).toBe('Run failed');

    await act(async () => {
      await result.current.run(async () => {
        throw new Error('');
      });
    });
    expect(result.current.error).toBe('Default failed');
  });

  it('maps auth failures to the generic message', async () => {
    const { result } = renderHook(() => useActionError('Default failed'));
    await act(async () => {
      await result.current.run(async () => {
        throw new Error('401 Unauthorized');
      });
    });
    expect(result.current.error).toBe('Incorrect username or password. Please try again.');
  });

  it('clear() dismisses the current error', async () => {
    const { result } = renderHook(() => useActionError('Save failed'));
    await act(async () => {
      await result.current.run(async () => {
        throw new Error('boom');
      });
    });
    expect(result.current.error).toBe('boom');
    act(() => result.current.clear());
    expect(result.current.error).toBe('');
  });
});

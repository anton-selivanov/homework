// @vitest-environment happy-dom
/**
 * Tests for `useFormLifecycle` — the shared save lifecycle every form hook
 * builds on: `saving`, the local `validationError`, the merged `saveError`,
 * and `executeSave` (run an async save, capture the failure, fire `onSuccess`).
 */
import { describe, it, expect, vi } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import { useFormLifecycle } from './useFormLifecycle';

describe('useFormLifecycle', () => {
  it('starts idle with no errors', () => {
    const { result } = renderHook(() => useFormLifecycle({ defaultErrorMessage: 'Save failed' }));
    expect(result.current.saving).toBe(false);
    expect(result.current.validationError).toBe('');
    expect(result.current.saveError).toBe('');
  });

  it('exposes a local validation error via saveError', () => {
    const { result } = renderHook(() => useFormLifecycle());
    act(() => result.current.setValidationError('Name is required'));
    expect(result.current.validationError).toBe('Name is required');
    expect(result.current.saveError).toBe('Name is required');
  });

  it('prefers the local validation message over the action error', async () => {
    const { result } = renderHook(() => useFormLifecycle({ defaultErrorMessage: 'Save failed' }));
    act(() => result.current.setValidationError('Local problem'));
    await act(async () => {
      await result.current.executeSave(async () => {
        throw new Error('Server problem');
      });
    });
    expect(result.current.validationError).toBe('Local problem');
    expect(result.current.saveError).toBe('Local problem');
  });

  it('clearErrors dismisses both the validation and action errors', async () => {
    const { result } = renderHook(() => useFormLifecycle({ defaultErrorMessage: 'Save failed' }));
    act(() => result.current.setValidationError('Local problem'));
    await act(async () => {
      await result.current.executeSave(async () => {
        throw new Error('Server problem');
      });
    });
    act(() => result.current.clearErrors());
    expect(result.current.validationError).toBe('');
    expect(result.current.saveError).toBe('');
  });

  it('surfaces the failure and skips onSuccess when a save fails', async () => {
    const { result } = renderHook(() => useFormLifecycle({ defaultErrorMessage: 'Save failed' }));
    const onSuccess = vi.fn();
    await act(async () => {
      await result.current.executeSave(async () => {
        throw new Error('boom');
      }, onSuccess);
    });
    expect(result.current.saveError).toBe('boom');
    expect(result.current.saving).toBe(false);
    expect(onSuccess).not.toHaveBeenCalled();
  });

  it('runs onSuccess and clears the prior error on a successful save', async () => {
    const { result } = renderHook(() => useFormLifecycle({ defaultErrorMessage: 'Save failed' }));
    // A failed attempt first…
    await act(async () => {
      await result.current.executeSave(async () => {
        throw new Error('boom');
      });
    });
    expect(result.current.saveError).toBe('boom');

    const onSuccess = vi.fn();
    await act(async () => {
      await result.current.executeSave(async () => {}, onSuccess);
    });
    expect(onSuccess).toHaveBeenCalledTimes(1);
    expect(result.current.saveError).toBe('');
    expect(result.current.saving).toBe(false);
  });

  it('keeps saving true while a save is in flight', () => {
    const { result } = renderHook(() => useFormLifecycle());
    // A save that never settles — `saving` must be true while it is pending.
    act(() => {
      void result.current.executeSave(() => new Promise<void>(() => {}));
    });
    expect(result.current.saving).toBe(true);
  });
});

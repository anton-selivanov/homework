// @vitest-environment happy-dom
/**
 * Tests for `useConfirmDelete` — the shared "confirm → delete → success"
 * idiom: dialog open state, the `canDelete` gate, the delete flow, and the
 * failure banner.
 */
import { describe, it, expect, vi } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import { useConfirmDelete } from './useConfirmDelete';

describe('useConfirmDelete', () => {
  it('starts closed with no in-flight delete or error', () => {
    const { result } = renderHook(() =>
      useConfirmDelete({ onDelete: vi.fn().mockResolvedValue(undefined) }),
    );
    expect(result.current.confirm).toBe(false);
    expect(result.current.deleting).toBe(false);
    expect(result.current.deleteError).toBe('');
  });

  it('opens via request() and closes via cancel()', () => {
    const { result } = renderHook(() =>
      useConfirmDelete({ onDelete: vi.fn().mockResolvedValue(undefined) }),
    );
    act(() => result.current.request());
    expect(result.current.confirm).toBe(true);
    act(() => result.current.cancel());
    expect(result.current.confirm).toBe(false);
  });

  it('request() is a no-op when canDelete is false', () => {
    const { result } = renderHook(() =>
      useConfirmDelete({
        canDelete: false,
        onDelete: vi.fn().mockResolvedValue(undefined),
      }),
    );
    act(() => result.current.request());
    expect(result.current.confirm).toBe(false);
  });

  it('deletes, fires onSuccess, and closes the dialog on confirm', async () => {
    const onDelete = vi.fn().mockResolvedValue(undefined);
    const onSuccess = vi.fn();
    const { result } = renderHook(() => useConfirmDelete({ onDelete, onSuccess }));

    act(() => result.current.request());
    await act(async () => {
      await result.current.confirmDelete();
    });

    expect(onDelete).toHaveBeenCalledTimes(1);
    expect(onSuccess).toHaveBeenCalledTimes(1);
    expect(result.current.confirm).toBe(false);
    expect(result.current.deleting).toBe(false);
    expect(result.current.deleteError).toBe('');
  });

  it('keeps the dialog open, skips onSuccess, and surfaces the error on failure', async () => {
    const onDelete = vi.fn().mockRejectedValue(new Error('nope'));
    const onSuccess = vi.fn();
    const { result } = renderHook(() =>
      useConfirmDelete({
        onDelete,
        onSuccess,
        defaultErrorMessage: 'Failed to delete',
      }),
    );

    act(() => result.current.request());
    await act(async () => {
      await result.current.confirmDelete();
    });

    expect(onDelete).toHaveBeenCalledTimes(1);
    expect(onSuccess).not.toHaveBeenCalled();
    expect(result.current.confirm).toBe(true);
    expect(result.current.deleteError).toBe('nope');
    expect(result.current.deleting).toBe(false);
  });

  it('dismissError() clears the failure banner', async () => {
    const { result } = renderHook(() =>
      useConfirmDelete({
        onDelete: vi.fn().mockRejectedValue(new Error('nope')),
        defaultErrorMessage: 'Failed to delete',
      }),
    );
    act(() => result.current.request());
    await act(async () => {
      await result.current.confirmDelete();
    });
    expect(result.current.deleteError).toBe('nope');
    act(() => result.current.dismissError());
    expect(result.current.deleteError).toBe('');
  });

  it('confirmDelete() is a no-op when canDelete is false', async () => {
    const onDelete = vi.fn().mockResolvedValue(undefined);
    const onSuccess = vi.fn();
    const { result } = renderHook(() =>
      useConfirmDelete({ canDelete: false, onDelete, onSuccess }),
    );
    await act(async () => {
      await result.current.confirmDelete();
    });
    expect(onDelete).not.toHaveBeenCalled();
    expect(onSuccess).not.toHaveBeenCalled();
  });
});

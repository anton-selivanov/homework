// @vitest-environment happy-dom
/**
 * Tests for the edit-subject form hook (`useEditSubject`).
 *
 * Seeds the form from the fetched subject, validates the name, then calls
 * `subjects.updateSubject` and fires `onSaved`. `useFormLifecycle` and
 * `useFetchResource` run REAL; only the `../api/*` adapters + router params
 * are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { FormEvent } from 'react';
import { subjects } from '../../api/subjects';
import { useEditSubject } from './useEditSubject';
import type { Subject } from '../../types';

vi.mock('react-router-dom', () => ({
  useParams: vi.fn(() => ({ id: '7' })),
}));
vi.mock('../../api/subjects', () => ({
  subjects: {
    getSubjectById: vi.fn(),
    createSubject: vi.fn(),
    updateSubject: vi.fn(),
    deleteSubject: vi.fn(),
  },
}));

const updatedSubject: Subject = { id: '7', name: 'Biology', color: '#22c55e', parent: true };
const getSubjectById = subjects.getSubjectById as unknown as ReturnType<typeof vi.fn>;
const createSubject = subjects.createSubject as unknown as ReturnType<typeof vi.fn>;
const updateSubject = subjects.updateSubject as unknown as ReturnType<typeof vi.fn>;
const deleteSubject = subjects.deleteSubject as unknown as ReturnType<typeof vi.fn>;

const formEvent = () => ({ preventDefault() {} }) as unknown as FormEvent;

import { useParams } from 'react-router-dom';
const mockUseParams = vi.mocked(useParams);

beforeEach(() => {
  vi.clearAllMocks();
  mockUseParams.mockReturnValue({ id: '7' });
  getSubjectById.mockResolvedValue(updatedSubject);
  createSubject.mockResolvedValue(updatedSubject);
  updateSubject.mockResolvedValue(updatedSubject);
  deleteSubject.mockResolvedValue(undefined);
});

describe('useEditSubject', () => {
  it('seeds the form from the loaded subject and is saveable', async () => {
    const { result } = renderHook(() => useEditSubject(() => {}));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.loadError).toBe('');
    expect(result.current.name).toBe('Biology');
    expect(result.current.description).toBe('');
    expect(result.current.color).toBe('#22c55e');
    expect(result.current.parent).toBe(true);
    expect(result.current.canSave).toBe(true);
    expect(getSubjectById).toHaveBeenCalledTimes(1);
    expect(getSubjectById).toHaveBeenCalledWith('7');
  });

  it('reports a load error on a non-404 failure (e.g. a server error)', async () => {
    getSubjectById.mockRejectedValue(new Error('Server error'));
    const { result } = renderHook(() => useEditSubject(() => {}));
    await waitFor(() => expect(result.current.loadError).toBeTruthy());
    expect(result.current.notFound).toBe(false);
    expect(result.current.name).toBe('');
  });

  it('models a missing subject (404) as notFound, not a load error', async () => {
    getSubjectById.mockResolvedValue(undefined);
    const { result } = renderHook(() => useEditSubject(() => {}));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.notFound).toBe(true);
    expect(result.current.loadError).toBe('');
    expect(result.current.name).toBe('');
  });

  it('blocks save on a blank name', async () => {
    const { result } = renderHook(() => useEditSubject(() => {}));
    await waitFor(() => expect(result.current.name).toBe('Biology'));
    act(() => result.current.setName('   '));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/name/i);
    expect(updateSubject).not.toHaveBeenCalled();
  });

  it('saves the trimmed name, color and parent flag, then calls onSaved', async () => {
    const onSaved = vi.fn();
    const { result } = renderHook(() => useEditSubject(onSaved));
    await waitFor(() => expect(result.current.name).toBe('Biology'));
    act(() => result.current.setName('  Zoology  '));
    act(() => result.current.setDescription('Cell biology'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(updateSubject).toHaveBeenCalledTimes(1));
    expect(updateSubject).toHaveBeenCalledWith('7', 'Zoology', 'Cell biology', '#22c55e', true);
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('omits the description when it is blank', async () => {
    const { result } = renderHook(() => useEditSubject(() => {}));
    await waitFor(() => expect(result.current.name).toBe('Biology'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(updateSubject).toHaveBeenCalledTimes(1));
    const args = updateSubject.mock.calls[0];
    expect(args[2]).toBeUndefined();
  });

  it('reports an error when the update fails and does not fire onSaved', async () => {
    updateSubject.mockRejectedValue(new Error('nope'));
    const onSaved = vi.fn();
    const { result } = renderHook(() => useEditSubject(onSaved));
    await waitFor(() => expect(result.current.name).toBe('Biology'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(result.current.saveError).toBeTruthy());
    expect(onSaved).not.toHaveBeenCalled();
  });

  it('requests delete with the loaded subject name and cancels cleanly', async () => {
    const { result } = renderHook(() => useEditSubject(() => {}));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.deleteTarget).toBeNull();
    act(() => result.current.requestDelete());
    expect(result.current.deleteTarget).toBe('Biology');
    act(() => result.current.cancelDelete());
    expect(result.current.deleteTarget).toBeNull();
    expect(deleteSubject).not.toHaveBeenCalled();
  });

  it('deletes the subject on confirm, then fires onSaved', async () => {
    const onSaved = vi.fn();
    const { result } = renderHook(() => useEditSubject(onSaved));
    await waitFor(() => expect(result.current.loading).toBe(false));
    act(() => result.current.requestDelete());
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    await waitFor(() => expect(deleteSubject).toHaveBeenCalledTimes(1));
    expect(deleteSubject).toHaveBeenCalledWith('7');
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('reports a delete error and does not fire onSaved when deletion fails', async () => {
    deleteSubject.mockRejectedValue(new Error('nope'));
    const onSaved = vi.fn();
    const { result } = renderHook(() => useEditSubject(onSaved));
    await waitFor(() => expect(result.current.loading).toBe(false));
    act(() => result.current.requestDelete());
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    await waitFor(() => expect(result.current.deleteError).toBeTruthy());
    expect(onSaved).not.toHaveBeenCalled();
    act(() => result.current.dismissDeleteError());
    expect(result.current.deleteError).toBe('');
  });

  it('create mode: empty form, no fetch, save creates the subject', async () => {
    mockUseParams.mockReturnValue({});
    const onSaved = vi.fn();
    const { result } = renderHook(() => useEditSubject(onSaved));
    expect(result.current.isCreate).toBe(true);
    expect(result.current.loading).toBe(false);
    expect(result.current.name).toBe('');
    expect(result.current.canSave).toBe(false);
    act(() => result.current.setName('Chemistry'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(createSubject).toHaveBeenCalledTimes(1));
    expect(createSubject).toHaveBeenCalledWith('Chemistry', undefined, '#3b82f6', false);
    expect(updateSubject).not.toHaveBeenCalled();
    expect(getSubjectById).not.toHaveBeenCalled();
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('create mode: blocks save on a blank name', () => {
    mockUseParams.mockReturnValue({});
    const { result } = renderHook(() => useEditSubject(() => {}));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/name/i);
    expect(createSubject).not.toHaveBeenCalled();
  });

  it('create mode: delete is a no-op', async () => {
    mockUseParams.mockReturnValue({});
    const { result } = renderHook(() => useEditSubject(() => {}));
    act(() => result.current.requestDelete());
    expect(result.current.deleteTarget).toBeNull();
    await act(async () => {
      await result.current.handleConfirmDelete();
    });
    expect(deleteSubject).not.toHaveBeenCalled();
  });
});

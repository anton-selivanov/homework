// @vitest-environment happy-dom
/**
 * Tests for the create/edit user form hook (`useEditUser`).
 *
 * Edit mode seeds the form from the user found in the `getAllUsers` list and
 * saves via `users.updateUser`; create mode (no id) skips the fetch and saves
 * via `users.createUser`. `useFormLifecycle` and `useFetchResource` run REAL;
 * only the `../../api/users` adapter + router params are mocked.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act, waitFor } from '@testing-library/react';
import type { FormEvent } from 'react';
import { users } from '../../api/users';
import { useEditUser } from './useEditUser';
import type { AdminUser } from '../../types';

vi.mock('react-router-dom', () => ({
  useParams: vi.fn(() => ({ id: '9' })),
}));
vi.mock('../../api/users', () => ({
  users: {
    getAllUsers: vi.fn(),
    getStaffUsers: vi.fn(),
    createUser: vi.fn(),
    updateUser: vi.fn(),
  },
}));

const targetUser: AdminUser = {
  id: 9,
  username: 'Carol',
  email: 'carol@x.com',
  role: 'EDITOR',
  active: true,
  parent: false,
};

const getAllUsers = users.getAllUsers as unknown as ReturnType<typeof vi.fn>;
const createUser = users.createUser as unknown as ReturnType<typeof vi.fn>;
const updateUser = users.updateUser as unknown as ReturnType<typeof vi.fn>;

const formEvent = () => ({ preventDefault() {} }) as unknown as FormEvent;

import { useParams } from 'react-router-dom';
const mockUseParams = vi.mocked(useParams);

beforeEach(() => {
  vi.clearAllMocks();
  mockUseParams.mockReturnValue({ id: '9' });
  getAllUsers.mockResolvedValue([targetUser]);
  createUser.mockResolvedValue(targetUser);
  updateUser.mockResolvedValue(targetUser);
});

describe('useEditUser', () => {
  it('edit mode: seeds the form from the loaded user and is saveable', async () => {
    const { result } = renderHook(() => useEditUser(() => {}));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.isCreate).toBe(false);
    expect(result.current.loadError).toBe('');
    expect(result.current.username).toBe('Carol');
    expect(result.current.email).toBe('carol@x.com');
    expect(result.current.role).toBe('EDITOR');
    expect(result.current.active).toBe(true);
    expect(result.current.parent).toBe(false);
    expect(result.current.canSave).toBe(true);
    expect(getAllUsers).toHaveBeenCalledTimes(1);
  });

  it('edit mode: models a missing user as notFound, not a load error', async () => {
    getAllUsers.mockResolvedValue([]);
    const { result } = renderHook(() => useEditUser(() => {}));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.notFound).toBe(true);
    expect(result.current.loadError).toBe('');
  });

  it('edit mode: reports a load error on a non-404 failure', async () => {
    getAllUsers.mockRejectedValue(new Error('Server error'));
    const { result } = renderHook(() => useEditUser(() => {}));
    await waitFor(() => expect(result.current.loadError).toBeTruthy());
    expect(result.current.notFound).toBe(false);
  });

  it('edit mode: saves the changed fields and fires onSaved', async () => {
    const onSaved = vi.fn();
    const { result } = renderHook(() => useEditUser(onSaved));
    await waitFor(() => expect(result.current.username).toBe('Carol'));
    act(() => result.current.setRole('ADMIN'));
    act(() => result.current.setNickname('Car'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(updateUser).toHaveBeenCalledTimes(1));
    expect(updateUser).toHaveBeenCalledWith(9, {
      email: 'carol@x.com',
      nickname: 'Car',
      role: 'ADMIN',
      active: true,
      parent: false,
      password: undefined,
    });
    expect(createUser).not.toHaveBeenCalled();
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('edit mode: includes a new password when provided', async () => {
    const { result } = renderHook(() => useEditUser(() => {}));
    await waitFor(() => expect(result.current.username).toBe('Carol'));
    act(() => result.current.setPassword('newpw'));
    act(() => result.current.setConfirmPassword('newpw'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(updateUser).toHaveBeenCalledTimes(1));
    expect(updateUser).toHaveBeenCalledWith(9, expect.objectContaining({ password: 'newpw' }));
  });

  it('edit mode: blocks save when passwords do not match', async () => {
    const { result } = renderHook(() => useEditUser(() => {}));
    await waitFor(() => expect(result.current.username).toBe('Carol'));
    act(() => result.current.setPassword('abc'));
    act(() => result.current.setConfirmPassword('xyz'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(result.current.saveError).toMatch(/match/i));
    expect(updateUser).not.toHaveBeenCalled();
  });

  it('create mode: no fetch, empty form, save creates the user', async () => {
    mockUseParams.mockReturnValue({});
    const onSaved = vi.fn();
    const { result } = renderHook(() => useEditUser(onSaved));
    expect(result.current.isCreate).toBe(true);
    expect(result.current.loading).toBe(false);
    expect(result.current.username).toBe('');
    expect(result.current.canSave).toBe(false);
    act(() => result.current.setUsername('reader'));
    act(() => result.current.setEmail('reader@x.com'));
    act(() => result.current.setPassword('secret'));
    act(() => result.current.setConfirmPassword('secret'));
    act(() => result.current.handleSave(formEvent()));
    await waitFor(() => expect(createUser).toHaveBeenCalledTimes(1));
    expect(createUser).toHaveBeenCalledWith({
      username: 'reader',
      nickname: '',
      email: 'reader@x.com',
      password: 'secret',
      role: 'READER',
      active: true,
      parent: false,
    });
    expect(updateUser).not.toHaveBeenCalled();
    expect(getAllUsers).not.toHaveBeenCalled();
    expect(onSaved).toHaveBeenCalledTimes(1);
  });

  it('create mode: blocks save on a blank username', () => {
    mockUseParams.mockReturnValue({});
    const { result } = renderHook(() => useEditUser(() => {}));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/username/i);
    expect(createUser).not.toHaveBeenCalled();
  });

  it('create mode: blocks save when the password is blank', () => {
    mockUseParams.mockReturnValue({});
    const { result } = renderHook(() => useEditUser(() => {}));
    act(() => result.current.setUsername('reader'));
    act(() => result.current.setEmail('reader@x.com'));
    act(() => result.current.handleSave(formEvent()));
    expect(result.current.saveError).toMatch(/password/i);
    expect(createUser).not.toHaveBeenCalled();
  });
});

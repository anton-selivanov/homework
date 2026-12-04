/**
 * State + orchestration for the create/edit user page (admin-only).
 *
 * `pages/EditUser.tsx` stays presentational (JSX only); this hook owns the
 * form state, client-side validation, and the API call — mirroring
 * `hooks/admin/useEditSubject.ts`.
 *
 * Two routes share it (like subjects):
 *   - create → `params.id` is null
 *   - edit   → `params.id` is set (username is immutable there)
 *
 * Validation lives here; the backend re-validates (400). On success the caller's
 * `onSaved` callback runs (the page navigates to the users list).
 */
import { useCallback, useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { useParams } from 'react-router-dom';
import { users as usersApi } from '../../api/users';
import type { Role } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useFormLifecycle } from '../core/useFormLifecycle';

export interface UseEditUserReturn {
  loading: boolean;
  loadError: string;
  notFound: boolean;
  isCreate: boolean;
  username: string;
  setUsername: (value: string) => void;
  nickname: string;
  setNickname: (value: string) => void;
  email: string;
  setEmail: (value: string) => void;
  role: Role;
  setRole: (value: Role) => void;
  parent: boolean;
  setParent: (value: boolean) => void;
  active: boolean;
  setActive: (value: boolean) => void;
  password: string;
  setPassword: (value: string) => void;
  confirmPassword: string;
  setConfirmPassword: (value: string) => void;
  saving: boolean;
  saveError: string;
  clearErrors: () => void;
  canSave: boolean;
  handleSave: (event?: FormEvent) => void;
}

export function useEditUser(onSaved: () => void): UseEditUserReturn {
  const params = useParams<{ id: string }>();
  const id = params.id != null ? Number(params.id) : NaN;
  const isCreate = params.id == null;

  const {
    data: allUsers,
    loading,
    error: loadError,
  } = useFetchResource(() => usersApi.getAllUsers(), [], { enabled: !isCreate });
  const target = allUsers?.find((u) => u.id === id) ?? null;
  const notFound = !isCreate && !loading && !loadError && target === null;

  const [username, setUsername] = useState('');
  const [nickname, setNickname] = useState('');
  const [email, setEmail] = useState('');
  const [role, setRole] = useState<Role>('READER');
  const [parent, setParent] = useState(false);
  const [active, setActive] = useState(true);
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  // Seed the form once the target loads (edit route only).
  useEffect(() => {
    if (!target) return;
    setUsername(target.username);
    setNickname(target.nickname ?? '');
    setEmail(target.email ?? '');
    setRole(target.role);
    setParent(Boolean(target.parent));
    setActive(Boolean(target.active));
    setPassword('');
    setConfirmPassword('');
  }, [target]);

  const { saving, saveError, setValidationError, clearErrors, executeSave } = useFormLifecycle({
    defaultErrorMessage: 'Failed to save user',
  });

  const handleSave = useCallback(
    (event?: FormEvent) => {
      event?.preventDefault();
      if (saving) return;
      if (!isCreate && !Number.isFinite(id)) return;

      if (isCreate && !username.trim()) {
        setValidationError('Username is required');
        return;
      }
      if (!email.trim()) {
        setValidationError('Email is required');
        return;
      }
      if (isCreate && !password) {
        setValidationError('Password is required');
        return;
      }
      if (password) {
        if (password.length < 3) {
          setValidationError('Password must be at least 3 characters');
          return;
        }
        if (password !== confirmPassword) {
          setValidationError('Passwords do not match');
          return;
        }
      }

      setValidationError('');
      void executeSave(async () => {
        if (isCreate) {
          await usersApi.createUser({
            username: username.trim(),
            nickname: nickname.trim(),
            email: email.trim(),
            password,
            role,
            active,
            parent,
          });
        } else {
          await usersApi.updateUser(id, {
            email: email.trim(),
            nickname: nickname.trim(),
            role,
            active,
            parent,
            password: password || undefined,
          });
        }
      }, onSaved);
    },
    [
      isCreate,
      id,
      saving,
      username,
      nickname,
      email,
      role,
      active,
      parent,
      password,
      confirmPassword,
      setValidationError,
      executeSave,
      onSaved,
    ],
  );

  const canSave =
    !saving &&
    (isCreate ? Boolean(username.trim() && email.trim() && password) : Boolean(email.trim()));

  return {
    loading,
    loadError: loadError?.message ?? '',
    notFound,
    isCreate,
    username,
    setUsername,
    nickname,
    setNickname,
    email,
    setEmail,
    role,
    setRole,
    parent,
    setParent,
    active,
    setActive,
    password,
    setPassword,
    confirmPassword,
    setConfirmPassword,
    saving,
    saveError,
    clearErrors,
    canSave,
    handleSave,
  };
}

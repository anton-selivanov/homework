/**
 * State + orchestration for the admin users page (admin-only).
 *
 * Owns the user list (via `useFetchResource`); creation/editing live on the
 * EditUser page, mirroring the `useAdminSubjects` split (list here, form there).
 * `pages/AdminUsers.tsx` stays presentational (JSX only). Reads go through
 * `api/users.ts` (admin-only on the backend); there is no delete flow here.
 */
import { useMemo } from 'react';
import { users as usersApi } from '../../api/users';
import type { AdminUser } from '../../types';
import { useFetchResource } from '../core/useFetchResource';

export interface UseAdminUsersReturn {
  users: AdminUser[];
  loading: boolean;
  listError: string;
  refetch: () => void;
}

export function useAdminUsers(): UseAdminUsersReturn {
  const {
    data: rawUsers,
    loading,
    error: listError,
    refetch,
  } = useFetchResource(() => usersApi.getAllUsers(), []);
  const users = useMemo(
    () =>
      (rawUsers ?? [])
        .slice()
        .sort((a, b) => a.username.localeCompare(b.username, undefined, { sensitivity: 'base' })),
    [rawUsers],
  );

  return {
    users,
    loading,
    listError: listError?.message ?? '',
    refetch,
  };
}

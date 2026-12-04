/**
 * Authentication state provider.
 *
 * Holds the `user` + `role` state, login/logout handlers, and provides
 * them via `UserContext`. Consumers use `useUser()` to access the
 * current session.
 *
 * Follows the same file split as `MediaContentProvider`:
 * context + hook in `UserContext.tsx`, stateful provider here.
 */
import { useState, useCallback } from 'react';
import type { User, LoginResponse } from '../types';
import { auth } from '../api/auth';
import { saveSession, clearSession, getUser } from '../api/session';
import { getNormalizedRole } from '../domain/permissions';
import { UserContext } from './UserContext';

export function UserProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<User | null>(() => getUser());

  const login = useCallback(async (username: string, password: string) => {
    const data: LoginResponse = await auth.login(username, password);
    saveSession(data.token, data.user);
    setUser(data.user);
  }, []);

  const logout = useCallback(() => {
    clearSession();
    setUser(null);
  }, []);

  const role = user ? getNormalizedRole(user) : null;

  return (
    <UserContext.Provider value={{ user, role, onLogout: logout, login }}>
      {children}
    </UserContext.Provider>
  );
}

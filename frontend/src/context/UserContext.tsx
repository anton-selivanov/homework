import { createContext, useContext } from 'react';
import type { User, Role } from '../types';

interface UserContextValue {
  user: User | null;
  role: Role | null;
  onLogout: () => void;
  login: (username: string, password: string) => Promise<void>;
}

export const UserContext = createContext<UserContextValue | null>(null);

export const useUser = () => {
  const ctx = useContext(UserContext);
  if (!ctx)
    throw new Error('useUser must be used within a <UserContext.Provider> (see UserProvider)');
  return ctx;
};

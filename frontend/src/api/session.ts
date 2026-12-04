/**
 * Centralized session (auth + user) state.
 *
 * Single source of truth for reading/writing `localStorage('token')` and
 * `localStorage('user')`.  Components and the HTTP layer both pull from
 * here so identity/role logic lives in exactly one place.
 */
import type { User } from '../types';

const TOKEN_KEY = 'token';
const USER_KEY = 'user';

/** Return the stored JWT, or `null`. */
export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

/** Return the stored user object, or `null`. */
export function getUser(): User | null {
  const raw = localStorage.getItem(USER_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw) as User;
  } catch {
    return null;
  }
}

/** Persist a new session (token + user) after a successful login. */
export function saveSession(token: string, user: User): void {
  localStorage.setItem(TOKEN_KEY, token);
  localStorage.setItem(USER_KEY, JSON.stringify(user));
}

/** Clear the stored session (logout). */
export function clearSession(): void {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

/** Return the user's numeric id, or `null` when unauthenticated. */
export function getUserId(): number | null {
  return getUser()?.id ?? null;
}

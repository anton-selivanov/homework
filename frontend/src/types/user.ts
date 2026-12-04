// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
import type { Role } from './auth';

/** A full account as managed by an admin (GET /api/user/all, and create/update responses). */
export interface AdminUser {
  id: number;
  username: string;
  /** Optional friendly display name shown to readers in place of the username. */
  nickname?: string | null;
  email: string;
  role: Role;
  active: boolean;
  parent: boolean;
}

/** Payload for creating a new account (POST /api/user). */
export interface CreateUserPayload {
  username: string;
  /** Optional friendly display name shown to readers in place of the username. */
  nickname?: string;
  email: string;
  password: string;
  role: Role;
  active?: boolean;
  parent?: boolean;
}

/** Partial payload for updating an account (PUT /api/user/:id). Omit a field to leave it unchanged. */
export interface UpdateUserPayload {
  email?: string;
  /** Optional: the friendly display name (a blank value clears it). */
  nickname?: string;
  role?: Role;
  active?: boolean;
  parent?: boolean;
  /** Optional new password; omit/blank to leave the password unchanged. */
  password?: string;
}

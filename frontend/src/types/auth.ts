// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
export type Role = 'ADMIN' | 'EDITOR' | 'READER';

export interface User {
  id: number;
  username: string;
  email: string;
  role: Role;
  /** Parent account (alice/bob); kids are every non-parent user. */
  parent?: boolean;
}

/** A lightweight staff-user reference (from GET /api/user) for owner/assignee pickers. */
export interface UserRef {
  id: number;
  username: string;
  /** Optional friendly display name; staff can prefer it via their name-display setting. */
  nickname?: string | null;
  role: string;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  user: User;
}

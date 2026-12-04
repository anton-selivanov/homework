// Users domain: staff/user lookups for owner & assignee pickers, plus admin account management.
// Routes through the shared request() helper (api/http).
import type { AdminUser, CreateUserPayload, UpdateUserPayload, UserRef } from '../types';
import { request } from './http';

export const users = {
  /**
   * GET /user — list staff users (EDITOR/ADMIN) for the owner/assignee pickers.
   * @returns the staff users.
   */
  getStaffUsers: (): Promise<UserRef[]> => request<UserRef[]>('/user'),

  /**
   * GET /user/all — admin: list every account (all roles).
   * @returns all users, ordered by id.
   */
  getAllUsers: (): Promise<AdminUser[]> => request<AdminUser[]>('/user/all'),

  /**
   * POST /user — admin: create a new account.
   * @param payload the account details (username/email/password/role, optional active/parent).
   * @returns the created account.
   */
  createUser: (payload: CreateUserPayload): Promise<AdminUser> =>
    request<AdminUser>('/user', { method: 'POST', body: JSON.stringify(payload) }),

  /**
   * PUT /user/:id — admin: partially update an existing account.
   * @param id the user id.
   * @param payload the fields to change; omitted fields are left unchanged.
   * @returns the updated account.
   */
  updateUser: (id: number, payload: UpdateUserPayload): Promise<AdminUser> =>
    request<AdminUser>(`/user/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),
};

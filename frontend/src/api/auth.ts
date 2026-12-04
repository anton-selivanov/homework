// Auth domain: login.
import type { LoginResponse, Role } from '../types';
import { request } from './http';

export const auth = {
  /**
   * POST /auth/login.
   * Backend returns a flat payload {id, username, email, role, token};
   * we normalize to {user, token} for the rest of the app.
   */
  login: async (username: string, password: string): Promise<LoginResponse> => {
    const data = await request<{
      token: string;
      id: number;
      username: string;
      email: string;
      role: string;
      parent: boolean;
    }>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    });

    return {
      token: data.token,
      user: {
        id: data.id,
        username: data.username,
        email: data.email,
        role: data.role as Role,
        parent: data.parent,
      },
    };
  },
};

// Settings domain: the current user's personal settings.
import type { SettingsResponse, UserSettings } from '../types';
import { request } from './http';

export const settings = {
  /**
   * GET /settings — read my parent flag + stored settings.
   * @returns the settings; `settings` is `null` when none were saved yet.
   */
  getSettings: (): Promise<SettingsResponse> => request<SettingsResponse>('/settings'),

  /**
   * PUT /settings — replace my personal settings.
   * @param body the full settings object (default subject + layout columns + reports).
   * @returns the saved settings.
   */
  updateSettings: (body: UserSettings): Promise<SettingsResponse> =>
    request<SettingsResponse>('/settings', {
      method: 'PUT',
      body: JSON.stringify(body),
    }),
};

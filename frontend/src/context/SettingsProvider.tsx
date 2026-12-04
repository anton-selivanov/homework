/**
 * Personal settings provider (see `SettingsContext.tsx`).
 *
 * Loads `GET /api/settings` once after login and keeps the effective settings
 * in shared state; `saveSettings` persists via `PUT /api/settings` and updates
 * the shared state so every consumer (e.g. the posts page defaults) sees
 * the new values immediately.
 */
import { useCallback, useEffect, useState } from 'react';
import { settings as settingsApi } from '../api/settings';
import type { UserSettings } from '../types';
import { canEdit } from '../domain/permissions';
import { DEFAULT_SETTINGS, normalizeSettings } from '../utils/settings';
import { useUser } from './UserContext';
import { SettingsContext } from './SettingsContext';

export function SettingsProvider({ children }: { children: React.ReactNode }) {
  const { role } = useUser();
  // Items per page is an editors-only setting: readers always get the
  // built-in default (10) — enforced here (the single source every list
  // reads) so a stale stored value never applies to them, and a
  // full-replacement save can't write one back to the server.
  const editorPageSize = canEdit(role);
  const [isParent, setIsParent] = useState(false);
  const [settings, setSettings] = useState<UserSettings>(DEFAULT_SETTINGS);

  useEffect(() => {
    let cancelled = false;
    settingsApi
      .getSettings()
      .then((res) => {
        if (cancelled) return;
        setIsParent(res.parent);
        setSettings({
          // Merge over the built-in defaults + the legacy `layoutMode` migration
          // (one shared, tested normalizer for load and save — `utils/settings`).
          ...normalizeSettings(res.settings, editorPageSize),
          // The user's own nickname lives on the account (top-level), not the blob.
          nickname: res.nickname ?? DEFAULT_SETTINGS.nickname,
        });
      })
      .catch(() => {
        // Keep the built-in defaults; the Settings page surfaces its own errors.
      });
    return () => {
      cancelled = true;
    };
  }, [editorPageSize]);

  const saveSettings = useCallback(
    async (next: UserSettings) => {
      // Readers never edit the page size (the Settings page hides it) — pin the
      // payload to the default so a stale value can't ride along in the
      // full-replacement blob.
      const payload = editorPageSize ? next : { ...next, pageSize: DEFAULT_SETTINGS.pageSize };
      const res = await settingsApi.updateSettings(payload);
      setIsParent(res.parent);
      // Normalize the returned blob through the same tested `normalizeSettings`
      // as the load path (no second, divergent merge); the nickname is echoed
      // back at the top level (it lives on the account, not the settings blob),
      // falling back to what we just saved.
      setSettings({
        ...normalizeSettings(res.settings, editorPageSize),
        nickname: res.nickname ?? next.nickname,
      });
    },
    [editorPageSize],
  );

  return (
    <SettingsContext.Provider value={{ isParent, settings, saveSettings }}>
      {children}
    </SettingsContext.Provider>
  );
}

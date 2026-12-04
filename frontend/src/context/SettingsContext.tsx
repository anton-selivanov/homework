import { createContext, useContext } from 'react';
import type { UserSettings } from '../types';

/**
 * The current user's personal settings (default subject filter, shared layout
 * column count, report visibility, favourites) plus their parent/kid status.
 *
 * Loaded once from `GET /api/settings` by `SettingsProvider` and shared with
 * every page that needs it (Completed page defaults, Settings page form,
 * admin pages). Follows the `UserContext` file split: context + hook here,
 * the stateful provider in `SettingsProvider.tsx`.
 */
export interface SettingsContextValue {
  /** Whether the current user has the parent account flag. */
  isParent: boolean;
  /** The effective settings (built-in defaults until the first saved value loads). */
  settings: UserSettings;
  /** Replace the stored personal settings (full replacement). */
  saveSettings: (next: UserSettings) => Promise<void>;
}

/** Built-in defaults + raw-blob normalization live in `utils/settings.ts` (pure, unit-tested). */
export const SettingsContext = createContext<SettingsContextValue | null>(null);

export const useSettings = () => {
  const ctx = useContext(SettingsContext);
  if (!ctx) throw new Error('useSettings must be used within a <SettingsProvider>');
  return ctx;
};

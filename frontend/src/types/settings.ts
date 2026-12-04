// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.
/**
 * The user's personal settings (backend: the `user.settings` JSON column,
 * saved at PUT /api/settings).
 */
export interface UserSettings {
  /** Default subject filter on the posts page; `null` = all subjects. */
  defaultSubjectId: string | null;
  /**
   * The shared layout preference (1–4): how many columns the app's lists render
   * and how wide its pages get (the width mapping lives in `utils/layout.ts`).
   */
  layoutColumns: number;
  /**
   * Whether the posts feed shows the viewer's errand auto-reports by default.
   * `null` = not yet saved (the built-in default is `false`).
   */
  showErrandReports?: boolean | null;
  /**
   * Items per page on the paged lists (1–100). Editors-only: readers don't see
   * the control and are always the built-in default (10) — `SettingsProvider`
   * pins it. `null` = not yet saved (the built-in default is 10).
   */
  pageSize?: number | null;
  /**
   * The single "Enable favourites" switch (editors only). When on, the viewer can
   * star posts, occasions and errands (from their detail / edit pages) and collect
   * them on their own Favourites page. `null` = not yet saved (the built-in default
   * is `false`).
   */
  favouritePostsEnabled?: boolean | null;
  /**
   * The consolidated starred list — posts, occasions and errands together, in the
   * order added. This is the single source of truth: `useFavourite` toggles
   * membership here and new saves write only this.
   */
  favouriteIds?: string[];
  /**
   * Legacy (pre-`layoutColumns`): the saved posts-page layout, "single" or
   * "two". `SettingsProvider` migrates it into `layoutColumns` on load; the
   * app never reads it directly and new saves leave it null.
   */
  layoutMode?: 'single' | 'two' | null;
  /**
   * How a staff member wants others' names displayed:
   * - `DEFAULT` (the app default) or `USERNAMES` → show the username,
   * - `NICKNAMES` → show the nickname (falling back to the username).
   * Readers always see the nickname regardless of this. `null` = not yet saved
   * (treated as `DEFAULT`).
   */
  nameDisplay?: NameDisplay | null;
  /**
   * The user's own nickname — the name readers see in place of their username.
   * It lives on the account (not the settings blob); `''` / `null` = not set.
   */
  nickname?: string | null;
}

/** How a staff member wants others' names displayed (a personal setting). */
export type NameDisplay = 'DEFAULT' | 'USERNAMES' | 'NICKNAMES';

/** GET /api/settings response: the parent flag + the stored settings. */
export interface SettingsResponse {
  parent: boolean;
  /** The current user's own nickname (shown in place of their username), or `null`. */
  nickname?: string | null;
  /** `null` when the user has not saved settings yet. */
  settings: UserSettings | null;
}

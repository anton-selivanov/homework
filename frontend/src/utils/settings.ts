// Settings domain: the built-in defaults + the normalization of a raw stored
// settings blob (possibly partial or legacy) into the effective `UserSettings`
// the app renders from.
//
// Pure and React-free: `context/SettingsProvider` calls `normalizeSettings`
// on load and after every save, and `settings.test.ts` pins the behavior.
import type { UserSettings } from '../types';

/** Built-in defaults, used until the user saves (or loads) their own settings. */
export const DEFAULT_SETTINGS: UserSettings = {
  defaultSubjectId: null,
  // The shared layout preference defaults to two columns (the classic feed width).
  layoutColumns: 2,
  // The list page size (infinite-scroll window) defaults to 10 — the only value
  // readers can have (an editors-only setting; `SettingsProvider` pins it).
  pageSize: 10,
  showErrandReports: false,
  // Favourites (editors only) is off by default, with an empty starred list.
  favouritePostsEnabled: false,
  favouriteIds: [],
  // Staff name display defaults to the app default (username); readers see the nickname.
  nameDisplay: 'DEFAULT',
  // The user's own nickname (shown to readers in place of the username) — empty until set.
  nickname: '',
};

/**
 * Normalize a raw stored settings blob (from `GET /api/settings`, or the
 * `PUT /api/settings` echo) into the effective settings the app renders from:
 * merge over the built-in defaults, default every optional field, and migrate
 * the legacy `layoutMode` ("single" | "two") into `layoutColumns`
 * (`layoutColumns` wins when present).
 *
 * The page size is editors-only: when `editorPageSize` is `false` (readers) it
 * is pinned to the built-in default, so a stale stored value never applies to
 * them. The blob's own `nickname` defaults to empty — the caller still layers
 * the top-level account nickname (the server echo vs. what was just saved).
 */
export const normalizeSettings = (
  stored: Partial<UserSettings> | null | undefined,
  editorPageSize: boolean,
): UserSettings => ({
  ...DEFAULT_SETTINGS,
  ...(stored ?? {}),
  layoutColumns:
    stored?.layoutColumns ?? (stored?.layoutMode === 'single' ? 1 : DEFAULT_SETTINGS.layoutColumns),
  pageSize: editorPageSize
    ? (stored?.pageSize ?? DEFAULT_SETTINGS.pageSize)
    : DEFAULT_SETTINGS.pageSize,
  showErrandReports: stored?.showErrandReports ?? DEFAULT_SETTINGS.showErrandReports,
  // Favourites (editors only) default off with an empty starred list when an
  // older blob has neither field.
  favouritePostsEnabled: stored?.favouritePostsEnabled ?? DEFAULT_SETTINGS.favouritePostsEnabled,
  // The consolidated starred list is the sole source of truth.
  favouriteIds: stored?.favouriteIds ?? [],
  // Staff name display defaults to the app default (username) when the blob is
  // explicit-null or the field is absent (an older blob).
  nameDisplay: stored?.nameDisplay ?? DEFAULT_SETTINGS.nameDisplay,
  // The blob's own nickname (if any) defaults to empty; the caller still
  // layers the top-level account nickname (the server echo, or what was saved).
  nickname: stored?.nickname ?? DEFAULT_SETTINGS.nickname,
});

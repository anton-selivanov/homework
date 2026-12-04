/**
 * Role-aware navigation model shared by the desktop `Sidebar` and the mobile
 * `BottomNav`, so the two never drift. Keep the icons/labels here as the
 * single source of truth.
 */
import { hasRole } from './permissions';
import type { Role } from '../types';

export interface NavItem {
  path: string;
  label: string;
  icon: string;
}

/**
 * The personal "Favorites" nav item (route `/favorites`).
 *
 * Deliberately NOT part of `getNavItems` (which stays a pure function of role
 * and is asserted exhaustively by `navigation.test.ts`): this item is a personal
 * feature, shown only to editors who have turned it on in their settings. The
 * nav surfaces (`Sidebar` / `BottomNav`) append it when `showFavouriteNav` is
 * true, so all three consumers agree on the icon/label here.
 */
export const FAVOURITE_NAV_ITEM: NavItem = {
  path: '/favorites',
  label: 'Favorites',
  icon: '\u{2B50}',
};

/**
 * Whether the "Favourites" nav item should be shown: the viewer is an editor
 * (EDITORS/ADMIN only) AND they have enabled the personal favourites feature in
 * their settings. Used by `resolveNavItems` (via `Sidebar` + `BottomNav`).
 */
export function showFavouriteNav(role: Role | null, favouritePostsEnabled: boolean): boolean {
  return hasRole(role, 'EDITOR') && favouritePostsEnabled;
}

/**
 * The two "chrome" items every role sees at the end of the nav: Settings
 * (a real route) and Log out (an action, not a route — surfaces render it as
 * a button wired to `onLogout`, hence the non-route sentinel `path`). The
 * single source of truth for their icons/labels so `Sidebar` and `BottomNav`
 * can't drift.
 */
export const SETTINGS_NAV_ITEM: NavItem = {
  path: '/settings',
  label: 'Settings',
  icon: '\u2699\uFE0F',
};

export const LOGOUT_NAV_ITEM: NavItem = {
  path: '__logout__',
  label: 'Log out',
  icon: '\u{1F512}',
};

export const CHROME_NAV_ITEMS: NavItem[] = [SETTINGS_NAV_ITEM, LOGOUT_NAV_ITEM];

/**
 * Return the navigation items visible to the given role.
 * A `null`/absent role yields the base (non-admin) set.
 */
export function getNavItems(role: Role | null): NavItem[] {
  const items: NavItem[] = [
    { path: '/search', label: 'Search', icon: '🔍' },
    { path: '/', label: 'Posts', icon: '\u{1F3C6}' },
    { path: '/schedule', label: 'Schedule', icon: '\u{1F4C5}' },
  ];
  if (hasRole(role, 'EDITOR')) {
    items.push({ path: '/errands', label: 'Errands', icon: '\u{1F4CB}' });
    // Quizzes are no longer a global nav item — the entry point is the
    // "🧩 Quiz" button in the Errands page header (pages/ErrandList).
  }
  if (hasRole(role, 'ADMIN')) {
    items.push({
      path: '/admin',
      label: 'Admin',
      icon: '\u{1F451}',
    });
  }
  return items;
}

/**
 * The full base nav list for a role, with the personal "Favourites" item
 * spliced in right after Posts when the editor enabled it. Both nav
 * surfaces (`Sidebar` / `BottomNav`) call this so the favourites-insertion
 * rule lives in exactly one place.
 */
export function resolveNavItems(role: Role | null, favouritePostsEnabled: boolean): NavItem[] {
  const items = getNavItems(role);
  if (showFavouriteNav(role, favouritePostsEnabled)) {
    items.splice(items.findIndex((i) => i.path === '/') + 1, 0, FAVOURITE_NAV_ITEM);
  }
  return items;
}

/**
 * Whether a nav item is active for the given `location.pathname`.
 *
 * Posts (`/`) is an exact match; every other item matches by prefix so that
 * nested routes (e.g. `/schedule/occasion`) keep their parent tab highlighted.
 * Shared by `Sidebar` (desktop) and `BottomNav` (mobile) so the two never
 * disagree about which item is active.
 */
export function isActiveItem(item: NavItem, pathname: string): boolean {
  if (item.path === '/') return pathname === '/';
  return pathname.startsWith(item.path);
}

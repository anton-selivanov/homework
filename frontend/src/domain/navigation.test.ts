/**
 * Unit tests for the role-aware navigation model.
 *
 * These cover the two pure concerns that both `Sidebar` (desktop) and
 * `BottomNav` (mobile) rely on:
 *   - `getNavItems`: which items are visible per role, and
 *   - `isActiveItem`: which item is highlighted for a given path.
 */
import { describe, it, expect } from 'vitest';
import {
  FAVOURITE_NAV_ITEM,
  getNavItems,
  isActiveItem,
  resolveNavItems,
  showFavouriteNav,
  SETTINGS_NAV_ITEM,
  LOGOUT_NAV_ITEM,
  type NavItem,
} from './navigation';
import type { Role } from '../types';

const home: NavItem = { path: '/', label: 'Posts', icon: '✅' };
const schedule: NavItem = { path: '/schedule', label: 'Schedule', icon: '📅' };

describe('getNavItems', () => {
  it('shows the two base items to READER and a null role', () => {
    for (const role of [null, 'READER'] as (Role | null)[]) {
      expect(getNavItems(role).map((i) => i.path)).toEqual(['/search', '/', '/schedule']);
    }
  });

  it('adds Errands for EDITOR (Quiz moved to the Errands page; no Subjects / Reset PW)', () => {
    expect(getNavItems('EDITOR').map((i) => i.path)).toEqual([
      '/search',
      '/',
      '/schedule',
      '/errands',
    ]);
  });

  it('adds the Admin hub for ADMIN (Subjects + Reset PW now live on the /admin page)', () => {
    expect(getNavItems('ADMIN').map((i) => i.path)).toEqual([
      '/search',
      '/',
      '/schedule',
      '/errands',
      '/admin',
    ]);
  });

  // `getNavItems` is a pure function of role only — it deliberately never
  // includes the personal Favourites item, which is role- AND settings-driven.
  it('never includes the personal Favourites item (that is settings-gated)', () => {
    for (const role of ['EDITOR', 'ADMIN'] as Role[]) {
      expect(getNavItems(role).some((i) => i.path === FAVOURITE_NAV_ITEM.path)).toBe(false);
    }
  });
});

describe('showFavouriteNav', () => {
  it('is true only for an editor/ADMIN who enabled favourites', () => {
    expect(showFavouriteNav('EDITOR', true)).toBe(true);
    expect(showFavouriteNav('ADMIN', true)).toBe(true);
  });

  it('is false for a READER even when the setting is on', () => {
    expect(showFavouriteNav('READER', true)).toBe(false);
    expect(showFavouriteNav(null, true)).toBe(false);
  });

  it('is false for an editor when the setting is off', () => {
    expect(showFavouriteNav('EDITOR', false)).toBe(false);
  });
});

describe('resolveNavItems', () => {
  it('splices Favourites right after Posts for an editor who enabled it', () => {
    expect(resolveNavItems('EDITOR', true).map((i) => i.path)).toEqual([
      '/search',
      '/',
      '/favorites',
      '/schedule',
      '/errands',
    ]);
  });

  it('keeps the base list for a READER even when the setting is on', () => {
    expect(resolveNavItems('READER', true).map((i) => i.path)).toEqual([
      '/search',
      '/',
      '/schedule',
    ]);
  });

  it('keeps the base list for an editor when the setting is off', () => {
    expect(resolveNavItems('EDITOR', false).map((i) => i.path)).toEqual([
      '/search',
      '/',
      '/schedule',
      '/errands',
    ]);
  });

  it('matches the sidebar/bottom-nav rule: same items, same order, per role', () => {
    expect(resolveNavItems('ADMIN', true).map((i) => i.path)).toEqual([
      '/search',
      '/',
      '/favorites',
      '/schedule',
      '/errands',
      '/admin',
    ]);
  });
});

describe('chrome nav items', () => {
  it('exposes Settings as a real route', () => {
    expect(SETTINGS_NAV_ITEM.path).toBe('/settings');
    expect(isActiveItem(SETTINGS_NAV_ITEM, '/settings')).toBe(true);
    expect(isActiveItem(SETTINGS_NAV_ITEM, '/schedule')).toBe(false);
  });

  it('exposes Log out as an action (a non-route sentinel path)', () => {
    expect(LOGOUT_NAV_ITEM.path.startsWith('/')).toBe(false);
  });
});

describe('isActiveItem', () => {
  it('treats the home item as an exact match', () => {
    expect(isActiveItem(home, '/')).toBe(true);
    expect(isActiveItem(home, '/schedule')).toBe(false);
    expect(isActiveItem(home, '/anything')).toBe(false);
  });

  it('matches other items by prefix so nested routes keep their parent highlighted', () => {
    expect(isActiveItem(schedule, '/schedule')).toBe(true);
    expect(isActiveItem(schedule, '/schedule/occasion')).toBe(true);
    expect(isActiveItem(schedule, '/errands')).toBe(false);
    expect(isActiveItem(schedule, '/')).toBe(false);
  });
});

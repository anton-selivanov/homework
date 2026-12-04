import { describe, it, expect } from 'vitest';
import { routes } from './routes';
import { FAVOURITE_NAV_ITEM, getNavItems } from '../domain/navigation';
import { hasRole } from '../domain/permissions';
import type { Role } from '../types';

const ROLES: (Role | null)[] = [null, 'READER', 'EDITOR', 'ADMIN'];
const routeByPath = new Map(routes.map((r) => [r.path, r]));

describe('navigation ↔ route table', () => {
  it('the route table is non-empty and has unique paths', () => {
    expect(routes.length).toBeGreaterThan(0);
    const paths = routes.map((r) => r.path);
    expect(new Set(paths).size).toBe(paths.length);
  });

  it('every nav item (for every role) resolves to a registered route', () => {
    for (const role of ROLES) {
      for (const item of getNavItems(role)) {
        expect(
          routeByPath.has(item.path),
          `nav item "${item.path}" (visible to ${role ?? 'guest'}) has no matching route`,
        ).toBe(true);
      }
    }
  });

  it('the settings-gated Favourites nav item also resolves to a registered route', () => {
    // Favourites is deliberately NOT in getNavItems (it's settings-gated, not
    // role-gated), so it gets its own explicit guard here.
    expect(routeByPath.has(FAVOURITE_NAV_ITEM.path)).toBe(true);
  });

  it('every nav item is accessible to the role that sees it', () => {
    for (const role of ROLES) {
      for (const item of getNavItems(role)) {
        const route = routeByPath.get(item.path);
        if (route?.minRole) {
          expect(
            hasRole(role, route.minRole),
            `${role ?? 'guest'} sees "${item.path}" but the route requires ${route.minRole}`,
          ).toBe(true);
        }
      }
    }
  });
});

# Navigation (`components/nav/`)

App navigation chrome: the desktop sidebar and the mobile bottom tab bar.
Both render the **same role-aware items** from `domain/navigation.getNavItems`,
so the two surfaces can't drift.

## Files

| File            | Role                                                                                                                                                      |
| --------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `Sidebar.tsx`   | Desktop sidebar; reads user/role from `UserContext`; props are layout-only (`narrow`, `onToggle`). Rendered only on wide viewports (see `AppShell`).      |
| `BottomNav.tsx` | Mobile bottom tab bar: the same `getNavItems` list, active item derived from the current route, plus the logout action. Rendered only on small viewports. |

## Invariants

- **No route definitions here.** The route table lives in `components/routes.tsx`;
  the nav _items_ live in `domain/navigation.ts`.
- Both surfaces read the current user from `UserContext` (single source of
  truth), not from props.

## Pointers

- Role-aware nav items + active-item matching: `domain/navigation.ts`.
- The viewport swap (sidebar vs. bottom bar): `components/AppShell.tsx`.

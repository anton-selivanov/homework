# Domain

Pure, framework-agnostic domain logic: role/permission rules and the role-aware
navigation model. No React, no HTTP, no state — just functions and data, which
makes them trivially unit-testable (see the `*.test.ts` files alongside).

## Modules

| Module        | Owns                                                                                                                                       |
| ------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| `permissions` | Role hierarchy + checks: `getNormalizedRole`, `canEdit`, `hasRole`, `isSealedErrandAssignee`, `canPreviewSealedErrand`, `canArchiveErrand` |
| `navigation`  | Role-aware nav items + active-item matching (the single source of truth for `Sidebar` + `BottomNav`)                                       |

## Conventions

- **Single source of truth** — anything that decides _"can this user do X?"_ or
  _"what does this role see in nav?"_ imports from here instead of hard-coding
  role comparisons.
- **Pure functions, no side effects** — no React, no `fetch`, no global state.
  Values in, values out, so they are covered by plain unit tests.
- **Client-side only** — these drive the UI (hiding affordances, shaping nav).
  The backend `security/` layer remains the authority for authorization: the
  client never grants access the server would deny (it only hides it early).

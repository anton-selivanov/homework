# Components

This directory contains all React UI components, organized by domain.

## Feature directories

Each feature directory owns its **own file catalog** in a `<dir>/README.md`
(single source of truth). This file is a map for _placement decisions only_ —
do **not** re-list individual component files here, or the list will drift.
Every feature directory above has its own README — that file is the
authoritative per-directory catalog.

| Directory      | Owns (feature)                                         |
| -------------- | ------------------------------------------------------ |
| `ui/`          | Reusable design-system primitives (see `ui/README.md`) |
| `errands/`     | Errand UI (non-route)                                  |
| `markdown/`    | Markdown / media rendering                             |
| `post-editor/` | Post creation & editing form                           |
| `schedule/`    | Weekly calendar grid (occasion view)                   |
| `auth/`        | Login + role-gating (`AuthGate`, `RequireRole`)        |
| `nav/`         | App navigation (sidebar + bottom nav)                  |
| `posts/`       | Post display & controls                                |
| `quiz/`        | Quiz form fields + errand quiz section                 |
| `occasions/`   | Occasion card + datetime field                         |
| `comments/`    | Comment section (notes + replies) under a detail page  |
| `search/`      | Unified search-result card                             |
| `AppShell.tsx` | App chrome: sidebar + route table (desktop & mobile)   |

## Decision guide

**"Where do I put my new component?"**

| Question                                               | Where                                                                  |
| ------------------------------------------------------ | ---------------------------------------------------------------------- |
| Is it a generic UI primitive (button, dialog, banner)? | `ui/`                                                                  |
| Is it a login screen or a role gate?                   | `auth/`                                                                |
| Is it part of app navigation?                          | `nav/`                                                                 |
| Does it display or manage posts?                       | `posts/`                                                               |
| Is it a search result row?                             | `search/`                                                              |
| Does it render or edit markdown?                       | `markdown/` or `post-editor/`                                          |
| Is it part of the occasion / calendar flow?            | `schedule/` (the weekly grid) or `occasions/` (detail card / form row) |
| Is it part of the errand or quiz flow?                 | `errands/` or `quiz/`                                                  |
| Is it the comment surface (notes / replies)?           | `comments/`                                                            |
| Is it app-level chrome (sidebar, routes)?              | Top-level `components/` (e.g. `AppShell`)                              |

**"Should I create a new `ui/` primitive?"**

- **Yes** if ≥ 2 existing components need the same behavior _and_ it is domain-agnostic.
- **No** if it is specific to one flow (e.g. the post editor) — keep it in that flow's directory.
- `ui/` components must be **pure presentational**: no API calls, no `useUser`, no domain logic.
- `ui/` components compose via `ReactNode` slots, not via `children`-only patterns.

**"How do I wire up a new `ui/` primitive?"**

1. Create `components/ui/MyComponent.tsx` with a colocated `MyComponent.module.css`.
2. Export the component as **default** (consistent with existing `ui/` primitives).
3. Import from `'../ui/MyComponent'` (or `'../../ui/MyComponent'` from nested dirs).
4. If the component accepts children / slots, type them as `ReactNode`.

## Conventions

- **CSS Modules** for all styling (no global CSS, no CSS-in-JS).
- **Default exports** for components (one default export per file).
- **Props interfaces** colocated in the component file, not in `types/`.
- **No business logic** in components — delegate to hooks (`hooks/`) or services (`services/`).
- **Error display** uses `InlineBanner` or `ResourceState` (see `ui/`).
- **Loading states** use `ui/Button` (`loading` / `loadingLabel`) for buttons, or `ResourceState` (for full-page states).

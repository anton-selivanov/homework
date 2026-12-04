# Frontend Architecture

## Reading Order

New to the codebase? Read top-down; each layer only depends on the ones below it.

1. `src/App.tsx` — entry point: `ToastProvider` + `UserProvider` + `BrowserRouter` + `AuthGate`.
2. `src/components/auth/AuthGate.tsx` — renders `Login` or `AppShell`.
3. `src/components/AppShell.tsx` — sidebar + route table (the "sitemap").
4. `src/pages/*` — route-level containers (thin; one file per route).
5. `src/hooks/*` — stateful logic, grouped by domain subdirectory (`core/`, `posts/`, `errands/`, `occasions/`, `quiz/`, `admin/`, `favourites/`, `seeders/`, `pages/`).
6. `src/api/*` — HTTP per domain + `http.ts` transport.
7. `src/utils/*`, `src/domain/*`, `src/services/*` — pure, React-free logic (unit-tested).
8. `src/components/*` — presentational UI (CSS Modules).
9. `src/context/*`, `src/types/*` — shared state + shared types.

## Documentation Map (single source of truth)

One owner per fact, so a change is made in one place. Where a fact appears in
more than one doc, the **owner** is authoritative and the rest are pointers.

| Fact                      | Owner (authoritative)                               | Pointers (keep in sync)                                                                  |
| ------------------------- | --------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| Route table               | `components/routes.tsx` (code)                      | this file → "Routes & Pages"; per-feature READMEs                                        |
| Directory layout          | this file → "Directory Layout"                      | `README.md`, per-directory `README.md`s                                                  |
| `ui/` primitives (props)  | the component files (JSDoc on each props interface) | `components/ui/README.md` (decision guide + examples), `components/README.md`, this file |
| Hooks catalog             | `hooks/README.md`                                   | this file                                                                                |
| Utils catalog             | `utils/README.md`                                   | this file                                                                                |
| Component placement rules | `components/README.md` (decision guide + dir map)   | this file                                                                                |
| Component file catalogs   | `components/*/README.md` (one per directory)        | `components/README.md` (map only)                                                        |
| Anti-patterns             | this file                                           | (none — keep single)                                                                     |

## Directory Layout

A quick map. **File-level catalogs live in each directory's `README.md` — that
is their single source of truth**, so this file deliberately does not re-list
the files (a second copy is exactly the kind of thing that drifts).

| Layer         | What it is                                                                                                                                                                    | Authoritative reference                           |
| ------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------- |
| `pages/`      | Route-level containers — fetch data, orchestrate presentational children. Thin; logic lives in a per-page controller hook.                                                    | `hooks/README.md`                                 |
| `components/` | Presentational + composite UI (no data fetching, CSS Modules), grouped by domain; `ui/` holds the design-system primitives.                                                   | `components/README.md`, `components/ui/README.md` |
| `hooks/`      | Stateful logic + cross-cutting concerns. One narrow slice per hook; `useFetchResource` is the canonical one-shot load; form hooks share a common contract.                    | `hooks/README.md` (the catalog)                   |
| `services/`   | Pure **async** business logic (no React) that orchestrates `api/` calls — `persistContent.ts`.                                                                                | `services/README.md`                              |
| `utils/`      | Pure **synchronous** functions (no React) — transforms, parsing, URL building, breakpoints.                                                                                   | `utils/README.md`                                 |
| `domain/`     | Pure business rules (no React) — `permissions.ts` (role hierarchy) + `navigation.ts` (role-aware nav).                                                                        | `domain/README.md`                                |
| `api/`        | Thin per-domain HTTP clients over the shared `http.ts` transport (`request`/`upload` + JWT).                                                                                  | `api/README.md`                                   |
| `context/`    | App-wide shared state: `ToastProvider` (toasts), `UserProvider`, `SettingsProvider`, `MediaContentProvider` (the editor's markdown text).                                     | `context/README.md`                               |
| `styles/`     | Design tokens (`tokens.css`) — colors, spacing, radii, breakpoints, z-index.                                                                                                  | `styles/tokens.css`                               |
| `types/`      | Shared TypeScript interfaces split by domain; `index.ts` is the barrel and the **canonical import surface** (`import { X } from '../types'`) — per-domain files are internal. | `types/index.ts`                                  |

## Choosing between `utils/`, `domain/`, and `services/`

All three are pure, React-free, and unit-tested — the only difference is _what kind_ of
logic lives there. Pick with this litmus test:

| The function…                                                                         | Goes in     |
| ------------------------------------------------------------------------------------- | ----------- |
| Encodes a **business rule** about the app (roles, permissions, which nav a role sees) | `domain/`   |
| Is a **pure async** operation orchestrating several `api/` calls (no UI state)        | `services/` |
| Is a **generic transform** on data / strings / dates / DOM contracts                  | `utils/`    |

When in doubt, `utils/` is the default home; promote to `domain/` the moment the rule is
about _who may do what_. `services/` is reserved for logic that would otherwise be an
un-testable blob inside a hook.

## Routes & Pages

> **The route table lives in `src/components/routes.tsx` — the single source of
> truth** (rendered by `AppShell`'s `AppRoutes`, guarded by `routes.test.ts`
> against `domain/navigation`). This doc deliberately does not re-list the
> routes: a second copy is exactly what drifts. Read `routes.tsx` for the current
> paths, elements, and `<RequireRole>` (`minRole`) guards.

- `App.tsx` owns `UserProvider` + `BrowserRouter`; `AuthGate` renders `Login`
  (no user) or `AppShell` (user present).
- Protected routes are wrapped in `<RequireRole role="…">`: the admin panel
  is ADMIN-only; errands and the quiz routes are EDITOR+ (staff-only — the
  backend's errand and quiz-pool domains reject READER and guests entirely,
  so the route guards and the API stay in agreement).
- The **Favorites** page (`/favorites`) is the one nav item gated by _settings_
  rather than role: `domain/navigation.showFavouriteNav(role, enabled)` returns
  true only for an EDITOR/ADMIN **and** when they have enabled the feature in
  Settings. `Sidebar` / `BottomNav` append `FAVOURITE_NAV_ITEM` in that case (so
  `getNavItems` stays a pure function of role). The starred set lives in the
  user's settings blob (`favouriteIds` — one list of posts, occasions and
  errands); the posts list + detail, the occasion detail / edit
  pages (★), the errand detail page, and the Favorites page all read/write it
  through one shared hook, `hooks/favourites/useFavourite(kind)`, so they
  never disagree about what is starred.
- Every "detail" page is a thin view over a controller hook — `PostDetail`
  → `usePostDetailPage`, `OccasionDetail` → `useOccasionDetailPage`,
  `ErrandDetail` → `useErrandDetail`, `QuizDetail` → `useQuizDetail`
  (each owns the fetch, its domain actions, and back/edit navigation); list
  pages use a `useXxxPage` hook. Detail pages keep their heavy presentational
  parts in separate components (`OccasionCard`, the `post-editor/` form,
  `SealedErrandView`).
- Post editing is **page-based** (no modal): the shared `PostEditorForm`
  (`components/post-editor/`) is hosted inline on `PostDetail` (edit,
  toggled by the ✏️ button; the list deep-links with `?edit=1`) and on
  `PostNew` (`/posts/new`, create) — the same wide-page idiom as the
  quiz/errand editors.

## 5-Table Read Surface

The backend's data model is the **5-table + product-kinds model** (`docs/DATA_MODEL.md`,
operational view in `backend/ARCHITECTURE.md`). The **wire contract is
unchanged** (`/api/post`, `/api/occasion`, `/api/errand`, …), but the page
**reads** travel the 5-table endpoints:

- **5-table API modules:** `api/products.ts`, `api/assignments.ts`,
  `api/records.ts` (+ `api/seed.ts` for the admin seeders card) over
  `GET /api/product` (with `?kind=` / `?subjectId=` / `?parentKind=` filters
  and the `legacy/{id}` bridge reads), `GET /api/assignment` (+
  `legacy/{id}`), and `GET /api/record` (the `?event=` / `?assignment=`
  filters).
- **Mapping adapters:** raw 5-table rows are narrowed into the legacy wire
  shapes the components render by `utils/mapping/.ts`
  (`toPosts`, `toOccasions`/`toOccasion`, `toQuizzes`, `toSubjects`) and
  `utils/mapping/.ts` (`toErrands`, `toErrandDetail`) — one place
  owns the row→shape rule per surface. The `legacyId` carried on each row is
  the bridge id the page navigates by (and the id its writes still travel).
- **Types:** `types/product.ts`, `types/assignment.ts`, `types/record.ts`
  (barrel-exported; the record row type is `RecordRow` — it must not shadow
  the TS built-in `Record<K, V>`).
- **The seam is the adapter:** pages render the legacy shapes unchanged and
  writes travel the stable wire endpoints — if a page starts reading a field
  the adapter doesn't produce, fix the adapter (and its test), not the
  component.

## Key Conventions

| Convention                                                                                                                                                                                                                                                        | Rationale                                                                                                                                                                                                                    |
| ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `utils/` files have **no React imports**                                                                                                                                                                                                                          | Enables unit testing without a render tree                                                                                                                                                                                   |
| Hooks receive `postId: number \| null`                                                                                                                                                                                                                            | Allows "new post" mode (no id yet)                                                                                                                                                                                           |
| Media types (`PendingMedia`, `PostMedia`) live in `types/post.ts`                                                                                                                                                                                                 | Eliminates duplicated local interfaces                                                                                                                                                                                       |
| `usePostMediaManager` is the public API for media                                                                                                                                                                                                                 | Consumers get one object; internal split is invisible                                                                                                                                                                        |
| One-shot data loads go through `useFetchResource`                                                                                                                                                                                                                 | One idiom for `{ data, loading, error }`; refetch via the hook's `refetch()` after mutations                                                                                                                                 |
| `useFetchResource` uses `{ enabled }` for conditional loads                                                                                                                                                                                                       | No more fake `'all'` deps; the intent is explicit at the call site                                                                                                                                                           |
| CSS Modules per component                                                                                                                                                                                                                                         | No global class collisions (AppShell now uses a module too)                                                                                                                                                                  |
| URL/markdown helpers are plain `utils/media/.ts` functions                                                                                                                                                                                                        | No React state needed; usable in components and hooks alike                                                                                                                                                                  |
| ADMIN routes wrapped in `<RequireRole>`                                                                                                                                                                                                                           | One place to enforce role; keeps the route table declarative                                                                                                                                                                 |
| User-facing errors go through `utils/errors.ts` → `getErrorMessage`                                                                                                                                                                                               | Consistent, safe wording (auth failures masked)                                                                                                                                                                              |
| Action failures surface via `InlineBanner`; load failures via `ResourceState`                                                                                                                                                                                     | One idiom for each kind of error; no ad-hoc error divs                                                                                                                                                                       |
| API datetimes are built with `utils/timezone.ts` → `localToIso` / `localDateStr`                                                                                                                                                                                  | Preserves the local calendar day; never use `Date.toISOString()` for API times                                                                                                                                               |
| Hook return types follow the `UseXReturn` naming convention                                                                                                                                                                                                       | Consistent, discoverable names for the objects each hook returns                                                                                                                                                             |
| If you add a domain that isn't backend-backed yet, colocate its mock dataset beside the adapter (`api/<domain>.mock.ts`) — no mock files exist today, every domain is live                                                                                        | Single source of truth; swap the adapter body for real HTTP later without touching pages                                                                                                                                     |
| Types are imported from `../types` (the barrel)                                                                                                                                                                                                                   | `types/index.ts` is canonical; per-domain files are internal                                                                                                                                                                 |
| A page is a **single default-export component** that calls its `useXPage` hook and renders                                                                                                                                                                        | No separate "presentational + wrapper" split (no rendering tests to benefit from it); keeps `pages/` consistent. Exception: `EditOccasion` defers mounting its form until the existing occasion loads (correct form seeding) |
| Actions: single mutate-with-banner → `useActionError`; also need a spinner + `onSuccess` → `useFormLifecycle`                                                                                                                                                     | `useFormLifecycle` wraps `useActionError` (`saving` + `executeSave(action, onSuccess)`); don't hand-roll `try/catch` + `getErrorMessage`                                                                                     |
| Pages are named after the thing they show, not the HTTP verb — a create page mirrors its `/…/new` route (`QuizNew` → `/quiz/new`, `PostNew` → `/posts/new`); `*Edit` is reserved for load-and-update pages (`EditOccasion`, `EditSubject`)                        | Consistent naming; a create page is never named `*Edit`                                                                                                                                                                      |
| A page and its controller hook share a name (`QuizNew` → `useQuizNew`, `PostNew` → `usePostNewPage`) — the page is a thin view, the hook owns form state + save                                                                                                   | One name per surface; easy to find the contract                                                                                                                                                                              |
| `*Detail` pages keep the chrome (top bar / edit card / badges) and orchestrate the hook; reusable domain UI is extracted to a presentational component under `components/<domain>/` (e.g. `quiz/QuestionList`, `occasion/OccasionCard`) driven by the page's hook | `pages/` stays thin; domain UI is reusable + unit-testable                                                                                                                                                                   |
| Single-line form controls (<select>/<input>/one textarea row) use the height tokens — `var(--control-height)` (44px) for standard fields, `var(--control-height-sm)` (34px) for the compact list-header/toolbar control line — never an ad-hoc `height`           | Keeps every dropdown and its sibling input the same height site-wide; native `<select>`/`<input>` compute intrinsic heights differently per browser, so pin the token (defined in `styles/tokens.css`) instead               |
| Hooks are named for the job they own, not the file (`useQuizDetail` = load + delete + inline edit; `useQuizForm` = just the title/subject fields)                                                                                                                 | Names reflect responsibility; prefer a thin job-specific hook over a generic one                                                                                                                                             |

> **Enforced by ESLint** (`frontend/eslint.config.js`): import types only from
> the `../types` barrel; no raw `fetch` outside `src/api/`; no `Date.toISOString()`
> in app code. Every other row above is a _convention_, not a lint rule —
> `npm run lint` will not catch a violation of it.

## Hooks Catalog

> **The hooks catalog lives in `src/hooks/README.md` — the single source of
> truth.** This section deliberately does not re-list the hooks (a second
> copy is exactly the kind of thing that drifts). The pure, unit-tested logic
> the hooks delegate to lives in `utils/`, `domain/`, and `services/`.

## Data Flow (Post + Media)

```
PostEditorForm (components/post-editor/)
  └─ usePostMediaManager(postId)
       ├─ useMediaUpload()           → pendingMedia[], blob URL lifecycle
       ├─ usePostMedia(postId)       → postMedia[], delete / update alt
       ├─ utils/media/.ts      → pure string ops (remove, insert, replace)
       └─ utils/media/.ts          → URL normalization + markdown image helpers
  └─ MarkdownEditor
       ├─ MediaPanel  (upload, preview grid, drag source)
       ├─ textarea    (markdown content, drop target)
       └─ MarkdownPreview → MarkdownMediaRenderer (render only)
```

## Adding a New Domain Module

A "domain module" is one feature area (posts, subjects, occasion, errands, quiz, …).
Each one is the same five-part pattern. Use **quiz** (or **errands**) as the
working reference — it exercises all five parts end to end:

1. **`types/<domain>.ts`** — define the entity interface(s). Re-export through
   `types/index.ts` so `import { X } from '../types'` keeps working. Add the
   internal-file header comment at the top of the file.
2. **`api/<domain>.ts`** — export a **named object** (not bare functions):
   `export const errands = { list, byId }`. Every method routes through
   `request()` / `upload()` from `api/http.ts`.
   - Real backend → `request<T>(...)`. (Every domain is backend-backed today.)
   - Hypothetically not backed yet → a colocated `<domain>.mock.ts` dataset the
     adapter reads; swap the adapter bodies for `request()` later, pages unchanged.
     (Template only — no mock files exist currently.)
   - **Error rule:** API methods **throw**; they do not swallow or
     `catch`/`return []`. The consuming hook/page decides how to surface it.
3. **`hooks/use<X>.ts`** (only if stateful) — fetch via `useFetchResource` for
   one-shot loads; expose a narrow `{ data, loading, error, refetch }` slice.
   For form state + submit, mirror `usePostForm` / `useOccasionForm`.
   Pure (no-React) logic belongs in `services/` (async), `domain/` (business rules), or `utils/` (generic transforms) — not a hook; see "Choosing between `utils/`, `domain/`, and `services/`" above.
4. **`pages/<Domain>Page.tsx`** — thin container: wire data + callbacks to
   presentational components. Use `InlineBanner` for action failures and
   `ResourceState` for load states.
5. **Register the route** in `components/AppShell.tsx` (wrap ADMIN-only routes
   in `<RequireRole role="ADMIN">`).

> **Deep links:** "open the editor for this item" flows use a domain-specific
> URL builder as the single source of truth — entity detail paths and the
> `/posts/new?parent=kind:id` pre-fill link (comments "Full editor ↗" → New
> Post page) are owned by `utils/entityNav.ts` (`entityPath` /
> `buildNewPostParentUrl` + `parseNewPostParentParam`), and occasions use
> `utils/schedule/.ts → buildEditOccasionUrl`; posts also use the `?edit=1`
> param as the single source of truth for `PostDetail`'s inline edit mode
> (opening the editor pushes the param so "back" first returns to the post's
> view; closing strips it with a replace). Add a new such flow with its own
> builder; do not inline route/query strings in components.

### ADR — why editor content lives in `MediaContentContext`

The post editor's markdown text is shared via `MediaContentContext`
(provided by `MediaContentProvider`) rather than threaded as
`content` / `onContentChange` props. Reason: the media layer
(`usePostMedia`, `usePostMediaManager`, `MediaPanel`, `MarkdownEditor`) needs
to **read and rewrite** the text (delete a reference, change alt text,
insert-at-cursor). Passing the value + setter through 4–5 components would
make every one of them a prop-plumbing dependency on the form, and the
`usePostForm` → manager boundary would have to expose the setter. Lifting the
single source of truth into a narrow context keeps each media component
decoupled from the form while still sharing exactly one piece of state.

This is deliberate and should be preserved: do not "simplify" it by reintroducing
content props into the media hooks/components without re-evaluating the coupling
costs above.

## Auth Flow

1. `App.tsx` → `AuthGate` reads the session from `localStorage` and renders
   `<Login />` when no user is present.
2. On successful login, `saveSession(token, user)` persists the JWT and the
   authenticated `<AppShell>` is rendered.
3. `UserContext` provides `{ user, role, onLogout, login }` globally.
4. `AppShell` renders the `<Sidebar>` + routed pages; ADMIN routes are wrapped
   in `<RequireRole role="ADMIN">`.
5. Every API call goes through `http.ts` → `request()` which injects the
   `Authorization: Bearer <token>` header. 401 responses throw → caller
   surfaces the error (via `getErrorMessage`). No manual token checks in
   pages/components.

## Developer Workflow: Implementing a New Feature

To maintain consistency across the stack, follow this sequence when adding a new domain field or feature:

1. **Backend:** Update Entity → DTO → Controller.
2. **Frontend Types:** Update the relevant interface in `src/types/<domain>.ts`.
3. **Frontend API:** Add/update the method in `src/api/<domain>.ts`.
4. **State Logic:** Update the relevant hook in `src/hooks/` (e.g., add state to `usePostForm`).
5. **UI Component:** Add the input field or display element in the component (e.g., `PostEditorForm`).
6. **Documentation:** Update `ARCHITECTURE.md` if architectural patterns were changed.

---

## Anti-patterns

Rules that keep this codebase clean. Violating any of them usually means the
right tool already exists — find it first.

- **No `useEffect` for derived state.** If a value can be computed from props
  or other state during render, compute it (or `useMemo`). `useEffect` is for
  reacting to external changes, not for mirroring values.
- **No global CSS classes.** Every component gets a `*.module.css`. The only
  exceptions are the global reset/typography in `src/index.css`, the design
  tokens in `src/styles/tokens.css`, and the shared `.ui-card` shell utility
  in `src/styles/card.css`. If a class must cross components, lift it into a
  shared component (e.g. `SubmitButton`).
- **No `catch {}` that returns `[]`.** `api/` methods throw. The page decides
  how to surface the failure (via `getErrorMessage` + `InlineBanner` or
  `ResourceState`).
- **No ad-hoc error divs.** Action failures → `InlineBanner`; load
  failures → `ResourceState`. Two idioms, two components, consistent markup.
- **No bespoke overlay / dialog chrome.** Reach for the `ui/` primitives
  (e.g. `ConfirmDialog`) instead of hand-rolling `stopPropagation` +
  backdrop click in each place.
- **No hand-rolled icon buttons or per-surface media markup.** Icon action
  controls (✏️ / 🗑️ / 💾) use `ui/IconButton`; rendering a single media item
  (image / video / YouTube / PDF / file) uses `markdown/MediaPreview`. Both are
  the shared home for markup that used to be copy-pasted across the detail
  pages and the editor.
- **No `Date.toISOString()` for API datetimes.** Use `localToIso` /
  `localDateStr` from `utils/timezone.ts` to preserve the local calendar day.
- **No imports of `types/<domain>.ts` directly.** Import from `../types`
  (the barrel). The per-domain files are internal.
- **No fake `deps` to satisfy `useFetchResource`.** Pass `{ enabled: … }`
  for conditional loads instead of `?? 'all'`.
- **No inline `fetch` in components.** Route through `api/<domain>.ts` so
  headers, base URL, and error normalization are defined once.
- **No duplicated create/edit form JSX.** When two surfaces render the same
  fields (e.g. an errand's create form and its inline edit form), extract a
  single presentational component that takes the shared form hook — the models
  are `PostEditorForm`, `errands/ErrandForm`, and `quiz/QuizFormFields`. The
  hook owns state + save (`useErrandForm`, `useQuizForm`), the component
  owns the markup, so the two paths can't drift. If you're about to copy the
  same `<label>` + `<input>` block into a second page, stop and extract it.

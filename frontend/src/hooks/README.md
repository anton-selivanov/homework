# Hooks

Stateful logic and cross-cutting concerns, kept **out of components and pages** so
that pages stay JSX-only and components stay presentational.

## Directory layout

Hooks are grouped by domain into subdirectories, mirroring the logical
categories below:

| Directory     | Category                                             | Hooks                                                                                                                                                                                                                                                                                                                                                                             |
| ------------- | ---------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `core/`       | Generic building blocks                              | `useFetchResource`, `useActionError`, `useFormLifecycle`, `useSeedWhenLoaded`, `useBack`, `useConfirmDelete`, `useMediaQuery`, `usePageLayout`, `usePagedResource`, `useVisibleWindow`                                                                                                                                                                                            |
| `posts/`      | Post + media domain                                  | `usePostForm`, `usePostDetailPage`, `usePostNewPage`, `useHabitPrefill`, `useParentPrefill`, `usePostsPage`, `usePostMedia`, `useMediaUpload`, `usePostMediaManager`, `useComments`, `useCommentInteractions`                                                                                                                                                                     |
| `favourites/` | Personal favourites (cross-domain)                   | `useFavourite(kind)` — reads / toggles the viewer's starred ids for a kind (`'post' \| 'occasion' \| 'errand'`) from the settings blob; `useFavouritesPage` — the `/favorites` page controller (the viewer's starred posts + occasions + errands)                                                                                                                                 |
| `seeders/`    | Admin seeder capture (cross-domain)                  | `useSeederToggle(kind)` — the ADMIN-only 🌱 toggle: adds / removes one entity (`'post' \| 'subject' \| 'occasion' \| 'quiz' \| 'errand' \| 'user'`) to / from the admin's active-editable seeder (loading the active seeder + its membership, then toggling); `useSeedPackages` — the `/admin/seeds` page controller (list / run / drop / import / export the individual seeders) |
| `errands/`    | Errand domain                                        | `useErrandForm`, `useErrandDetail`, `useErrandDetailMode`, `useErrandList`, `useErrandTasks`, `useErrandArchive`                                                                                                                                                                                                                                                                  |
| `occasions/`  | Occasion / calendar                                  | `useOccasionForm`, `useSchedulePage`, `useScheduleView`, `useOccasionDetailPage`, `useEditOccasionPage`, `useOccasionDateTime`, `useWeekGrid`                                                                                                                                                                                                                                     |
| `quiz/`       | Quiz + questions                                     | `useQuizForm`, `useQuizDetail`, `useQuizNew`, `useQuizList`, `useQuizQuestionEdit`, `useTakeQuiz`, `useQuizLink`                                                                                                                                                                                                                                                                  |
| `admin/`      | Admin / subjects                                     | `useAdminSubjects`, `useEditSubject`, `useAdminUsers`, `useEditUser`, `useAdminAuditLogs`                                                                                                                                                                                                                                                                                         |
| `pages/`      | Page controllers (no-domain pages: search, settings) | `useSearchPage`, `useSettingsPage`                                                                                                                                                                                                                                                                                                                                                |

> **Where's the comments domain?** `useComments` / `useCommentInteractions`
> live under `posts/` (not a `comments/` dir) because a comment **is** a post
> with a parent — the read is `api/products.getComments` (the 5-table
> `GET /product/comments`), the legacy writes are `api/posts`, and the UI is
> `components/comments/`. The hooks sit with `posts/` to reflect that model.

Import paths are relative: e.g. from `hooks/posts/` → `import {
useFetchResource } from '../core/useFetchResource'`; from `pages/PostsList.tsx`
→ `import { usePostsPage } from '../hooks/posts/usePostsPage'`.

Hooks here split into three groups by reuse:

- **Generic building blocks** — reusable anywhere (fetching, error surfacing,
  viewport). Prefer these over re-rolling your own `useState` + `useEffect`.
- **Page controllers** — the orchestration hook for a single route (the
  "view model"). One per page; the page just renders. A controller lives in its
  feature's domain dir (`usePostsPage` → `posts/`, `useSchedulePage` →
  `occasions/`); `pages/` holds controllers for pages whose feature has no
  domain of its own (search, settings).
- **Domain hooks** — a narrow slice of one feature (post media, occasion
  dates, week grid).

## Which hook should I use?

| You want to…                                      | Use                               |
| ------------------------------------------------- | --------------------------------- |
| Fetch something one-shot (by id, a filtered list) | `useFetchResource`                |
| Run a save/delete/add and surface its failure     | `useActionError`                  |
| Save a form (loading + error + success callback)  | `useFormLifecycle`                |
| Branch on mobile vs. desktop in JS                | `useIsMobile` / `useScheduleGrid` |
| Create/edit a post (title/subject/save)           | `usePostForm`                     |
| Create/edit an occasion (fields + start/end/save) | `useOccasionForm`                 |
| Create/edit an errand (fields + save)             | `useErrandForm`                   |
| Manage a post's media (pending + server + cursor) | `usePostMediaManager`             |
| Handle the occasion start/end datetime fields     | `useOccasionDateTime`             |
| Turn a week of occasions into grid data           | `useWeekGrid`                     |
| Wire up a route (URL params, fetch, navigation)   | the `use…Page` controller         |

## Generic building blocks

| Hook                                                 | What it does                                                                                                                                                                                                                                                                                                                                                                    |
| ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `useFetchResource`                                   | Run an async fetcher → `{ data, loading, error, refetch }`. Uses `AbortController` for cancellation; `{ enabled }` for conditional loads. The canonical pattern for one-shot loads — prefer it over inline `useEffect` fetching.                                                                                                                                                |
| `useActionError`                                     | Surface an in-flight action's failure: `{ error, clear, run }`. `run(action)` never throws — it stores a user-friendly message on `error` and returns a success flag. Pairs with `ui/InlineBanner`.                                                                                                                                                                             |
| `useFormLifecycle`                                   | Wraps `useActionError` and adds `saving` + `executeSave(action, onSuccess)`. The base for form submissions.                                                                                                                                                                                                                                                                     |
| `useSeedWhenLoaded`                                  | Seed form state **exactly once** when an async-loaded source first appears (the "can't `useState(initial)` from an async value" case). Used by the edit/detail page controllers.                                                                                                                                                                                                |
| `useBack`                                            | "Back" navigation — `navigate(-1)` when there's history, else a fallback route (default `/`). Shared by the post detail/create pages so their back buttons never drift.                                                                                                                                                                                                         |
| `useConfirmDelete`                                   | "Confirm → run an async delete → react on success" flow (wraps `useFormLifecycle` + owns the confirm-dialog open state + request/cancel). Shared by every boolean-confirm delete surface (e.g. `PostDetail`, `OccasionDetail`, `useErrandDetail`).                                                                                                                              |
| `useMediaQuery` (+ `useIsMobile`, `useScheduleGrid`) | Reactive `window.matchMedia` via `useSyncExternalStore`. `useIsMobile` = the mobile shell breakpoint; `useScheduleGrid` = the 7-day grid breakpoint. The query strings live in `utils/breakpoints.ts` (single source of truth) and `breakpoints.test.ts` keeps the CSS `@media` boundaries in sync.                                                                             |
| `usePageLayout`                                      | The user's shared layout preference (Settings → layout columns): the column count lists render at, the shared page max-width (`utils/layout.maxWidthForColumns`), and an optimistic `setColumns` that persists the choice to settings. Mobile (≤768px) is always 1 column. Consumed by every list page and the detail/edit pages, so the width follows the preference app-wide. |
| `usePagedResource`                                   | Server-paged list with infinite scroll: loads page 0, then appends via `loadMore()` (wire it to `ui/InfiniteScrollSentinel`); `hasMore` mirrors the server's stop flag; a session token drops stale / interleaved responses (the "latest wins" idiom). For lists the backend pages.                                                                                             |
| `useVisibleWindow`                                   | Client-side infinite scroll: window an already-loaded (in-memory) list — first `pageSize` items visible, `showMore()` extends the window (pairs with `ui/InfiniteScrollSentinel` + `hasMore`). For lists fetched in one go and filtered client-side (errands, search, favourites).                                                                                              |

## Page controllers

Each mirrors its route; the page component is thin and just renders it.

| Hook                    | Page / route                                    | Owns                                                                                                                                                                                                                |
| ----------------------- | ----------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `usePostsPage`          | `PostsList` (`/`) — the posts list              | subject filter, delete flow, subjects + posts fetches (the reads travel the 5-table product API — `kind=post`/`kind=subject` — the report/comment toggles filter client-side)                                       |
| `usePostDetailPage`     | `PostDetail` (`/posts/:id`)                     | post fetch, inline edit-mode toggle (incl. the `?edit=1` deep-link), the editor's subject fetch, delete flow                                                                                                        |
| `usePostNewPage`        | `PostNew` (`/posts/new`)                        | the EDITOR+ gate, the subjects + habit-errand fetches, the habit-proof defaults (pre-filled title + proof link), and the created-post navigation                                                                    |
| `useSchedulePage`       | `Schedule` (`/schedule`)                        | occasion fetch, week/month/year view + drill-down nav, event actions, the `readOnly` authorization gate                                                                                                             |
| `useEditOccasionPage`   | `EditOccasion` (`/schedule/edit`)               | URL-param extraction, fetch the existing occasion                                                                                                                                                                   |
| `useOccasionDetailPage` | `OccasionDetail` (`/schedule/occasion`)         | occasion fetch, back-to-schedule + edit navigation, delete flow                                                                                                                                                     |
| `useQuizList`           | `QuizList` (`/quiz`)                            | load quizs, delete flow (confirm + refetch)                                                                                                                                                                         |
| `useQuizDetail`         | `QuizDetail` (`/quiz/:id`)                      | quiz + questions fetch, delete-question flow (the inline edit form delegates to `useQuizForm`)                                                                                                                      |
| `useQuizNew`            | `QuizNew` (`/quiz/new`)                         | thin wrapper over `useQuizForm` (create), save → navigate to the new quiz                                                                                                                                           |
| `useQuizQuestionEdit`   | `QuizQuestionEdit` (`/quiz/:quizId/question/…`) | load (edit mode), prompt/type/options/correct-answer state, validation, save                                                                                                                                        |
| `useErrandList`         | `ErrandList` (`/errands`)                       | load errands, inline create toggle                                                                                                                                                                                  |
| `useErrandDetail`       | (composes into `useErrandDetailMode`)           | load errand; composes `useErrandTasks` (task actions), `useConfirmDelete` (delete), `useErrandArchive` (archive) and re-exposes them (the edit FORM is the shared `ErrandForm` component driven by `useErrandForm`) |
| `useErrandDetailMode`   | `ErrandDetail` (`/errands/:id`)                 | the page's single controller: composes `useErrandDetail` + `useErrandForm` and owns the view/edit toggle, the owner sealed-preview toggle, the sealed derivation, the subject color, and the progress values        |

## Domain hooks

| Hook                  | What it does                                                                                                                                                                                                                                                                                  |
| --------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `usePostForm`         | Post title/subject state + the save flow (delegates to `usePostMediaManager.persistPost`). Mirrors `useOccasionForm` in naming (`saving` / `error` / `canSave` / `handleSave`).                                                                                                               |
| `useOccasionForm`     | Occasion create/edit fields + save (create or update). Start/end datetime delegated to `useOccasionDateTime`. The `EditOccasion` page renders the shared `occasions/OccasionForm` component off this hook.                                                                                    |
| `useOccasionDateTime` | Start/end `{ date, time, period }` state (12-hour form) + `getIsoTimes()` for the API.                                                                                                                                                                                                        |
| `useScheduleView`     | Week / month / year view navigation: the `view` state, per-view anchors (`monthAnchor`, `year`), shift/Today handlers, drill-down (month → week, year → month), and `monthCounts` (per-month occasion counts). Extracted from `useSchedulePage` so the anchor math is independently testable. |
| `useMobileDayNav`     | Mobile single-day navigation for the weekly grid: the selected-day index + prev/next handlers (arrows step by DAY, crossing into the adjacent week at the boundaries via `utils/schedule/`) + the "Today" jump + the day label.                                                               |
| `usePostMediaManager` | **Composition root for a post's media** — composes `useMediaUpload` + `usePostMedia` + the editor cursor. Returns `{ pending, server, cursor, persistPost, totalMediaCount }`.                                                                                                                |
| `useMediaUpload`      | Pending (local) media: file selection, blob-URL lifecycle, `uploadAllPending`.                                                                                                                                                                                                                |
| `usePostMedia`        | Server media: list, delete, update alt text, reload.                                                                                                                                                                                                                                          |
| `useHabitPrefill`     | The `?habitErrand=<id>` deep-link slice for `usePostNewPage` (Habit Proof): loads the habit errand, derives the editor defaults, and owns the complete-then-navigate success flow.                                                                                                            |
| `useParentPrefill`    | The `?parent=kind:id` deep-link slice for `usePostNewPage` (a comment): parses the param via `utils/entityNav`, loads the parent (post/errand/occasion), and derives the "Re:" title / subject / `[Re]` first line.                                                                           |
| `useWeekGrid`         | Derive week dates, labels, and events-by-date from `events` + `currentWeekStart`.                                                                                                                                                                                                             |
| `useQuizForm`         | Quiz create/edit form (title + subject). Shared by `useQuizNew` (create) and `useQuizDetail` (inline edit) so the two can't drift; both render the shared `quiz/QuizFormFields` component.                                                                                                    |
| `useQuizLink`         | Link / re-link a quiz to a QUIZ errand (quiz picker + selected id + in-flight guard + shared error). Drives the presentational `quiz/QuizSection`, keeping the link flow out of the component.                                                                                                |
| `useErrandForm`       | Errand create/edit fields + picker fetches (staff + subjects) + validation + save. The create form (`ErrandCreator`) and the `ErrandDetail` page both render the shared `errands/ErrandForm` component off this hook so they can't drift.                                                     |
| `useErrandTasks`      | SIMPLE task checklist actions for `ErrandDetail` (toggle / add / remove / weight / proof links) + the shared task error channel. Composed by `useErrandDetail` and re-exposed as the `tasks` slice (handed to the body/sealed components as one object).                                      |
| `useErrandArchive`    | Owner/ADMIN archive–unarchive toggle: permission check, in-flight guard, error surface. Composed (and re-exposed) by `useErrandDetail`.                                                                                                                                                       |

## Form hooks — shared contract

The create/edit form hooks (`usePostForm`, `useOccasionForm`, `useQuizForm`,
`useQuizQuestionEdit`, `useErrandForm`) expose one shared
surface so a page can drive any of them the same way. `useQuizNew` /
`useQuizDetail` are thin adapters over `useQuizForm`, and the
`ErrandCreator` / `ErrandDetail` pages each use `useErrandForm` directly.
Follow it when adding a form hook:

| Member             | Contract                                                                                                                                                                                                                          |
| ------------------ | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `saving`           | `true` while a save is in flight.                                                                                                                                                                                                 |
| `canSave`          | `true` when the form is valid **and** not already saving — wire it to the save button's `disabled`.                                                                                                                               |
| `handleSave`       | `(event?: FormEvent) => void`. Validates then persists. Works as `<form onSubmit={handleSave}>` **or** a top-bar `onClick={() => handleSave()}` — the event is optional and `preventDefault()` is called only when one is passed. |
| `saveError`        | User-friendly failure message (local validation or server error), `''` when none.                                                                                                                                                 |
| `clearErrors`      | Dismiss the save and/or validation errors.                                                                                                                                                                                        |
| optional id fields | Numeric select fields (subject, assignee…) use `number \| ''`, where `''` means "none". In `onChange`: `e.target.value === '' ? '' : Number(e.target.value)`. In the payload: `field === '' ? undefined : field`.                 |
| seeding            | Seed fields from an async load with `useSeedWhenLoaded` (see Conventions).                                                                                                                                                        |

## Conventions

- **Return stable references.** Every leaf returned by a hook is either state, a
  `useRef`, or a `useCallback`, so consumers that destructure a specific member
  keep a stable reference for their own dependency lists. Don't add a new
  `useMemo`-free derived value to a return object unless a consumer needs it —
  the whole-object reference changes every render.
- **Editor content is not threaded as a prop.** The post editor's markdown text
  lives in `MediaContentContext`; the media hooks read/rewrite it via
  `useMediaContent()` rather than taking `content` / `onContentChange`
  arguments. See `ARCHITECTURE.md` → "ADR — why editor content lives in
  MediaContentContext" before "simplifying" this.
- **Errors:** `api/` methods throw. Hooks surface failures through
  `useActionError` / `useFormLifecycle` (which call `getErrorMessage`) rather
  than swallowing them or returning a `[]` fallback.
- **Form seeding from an async load:** seed the form fields **once** with
  `useSeedWhenLoaded` when the fetched entity arrives (used by
  `useQuizForm` / `useQuizQuestionEdit`). The one deliberate exception is
  `usePostForm`, which re-seeds in a `useEffect` keyed on `[post, subjects]`
  because its subject-id fallback needs the late-loading subject list — a
  genuine re-seed, not a one-shot seed. The same exception applies to
  `useSettingsPage`, which re-seeds its fields when the provider's settings
  change (e.g. after the settings page saves its own values).

## Testing

The policy — what we test, and what we deliberately don't:

- **Test the pure + hook layer, not the JSX.** `utils/`, `domain/`, and
  `services/` are unit-tested (Vitest, colocated `*.test.ts`), as are the
  stateful hooks (colocated `*.test.tsx`). Presentational components and thin
  pages are generally **not** unit-tested — they render a tested hook and its
  props 1:1, so a test would mostly re-assert JSX.
- **Don't chase a coverage % on components.** Put new behavior in a pure
  function (`utils/`/`domain/`/`services/`) or a hook and test _that_ — that's
  where the risk is. A component test earns its place by covering real logic
  (e.g. the branch logic in `SmartLink`), not by line count.
- **Mock the `api/` layer, not the network.** Hook tests mock `api/<domain>` so
  a unit exercises one hook's logic in isolation (see the `*.test.tsx` files).
- **Run it:** `npm test` (once) or `npm run test:watch`; a single file via
  `npx vitest run src/<path>/<name>.test.ts`.

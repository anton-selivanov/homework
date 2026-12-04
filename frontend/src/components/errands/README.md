# Errand UI (`components/errands/`)

The errand building blocks, shared by **three** surfaces so they cannot drift:

- **Create** — the `ErrandList` page hosts `ErrandCreator` → `ErrandForm`.
- **Edit** — the `ErrandDetail` page hosts `ErrandForm` (inline edit) + the body sections.
- **Sealed** — `SealedErrandView`: what an _assignee_ sees on a shared errand, or
  what the _owner_ sees when previewing that view.

These components are **presentational only** — state and actions live in the
controller hooks (`useErrandDetailMode`, `useErrandForm`, `useQuizLink`, `useTakeQuiz`),
and the sealed/editor permission rules live in `domain/permissions.ts`.

## Files

| File                          | Role                                                                                                                                                                       |
| ----------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `ErrandForm.tsx`              | The shared create/edit form (8 core fields). State + save in `useErrandForm`. Used by create AND edit.                                                                     |
| `ErrandCreator.tsx`           | The create wrapper on the list page (hosts `ErrandForm` + its success navigation).                                                                                         |
| `ErrandCard.tsx`              | The list-page errand card (shared `ui/CardHeader` + archive toggle, the optional progress bar, the description, the `ui/MetaRow` Due/Kind footer).                         |
| `ErrandListToolbar.tsx`       | The list-page filter/action toolbar (Author/Assignee `ui/FilterSelect`s + counts, ↺ reset, 1–4 layout select, 🗄️ archived toggle) — the `PageHeader` `layout="list"` slot. |
| `ErrandFavouriteControls.tsx` | The detail-page top-bar favourite cluster (the personal ★ + the admin 🌱 seeder toggle), owning the `useFavourite` / `useSeederToggle` wiring.                             |
| `ErrandTopBar.tsx`            | The detail-page top bar — a thin wrapper over `ui/PageHeader` (`layout="detail"`) supplying the copy link + ✏️/💾/🗄️/🗑️ actions (via `ui/IconButton`).                     |
| `ErrandMetaBadges.tsx`        | The detail-page meta badge row (subject / assignee / kind / recurrence).                                                                                                   |
| `ErrandTaskList.tsx`          | The SIMPLE task checklist. One implementation, many modes (sealed / view / edit) via props.                                                                                |
| `ErrandSection.tsx`           | The content card ("Tasks" / "Habit"); `title` is optional — the QUIZ card omits it (the `quiz/QuizSection` header row is its heading). Shared by detail + sealed views.    |
| `HabitSection.tsx`            | The HABIT body: streak, "done today", "Write proof" CTA. `sealedFor` adds the sealed note.                                                                                 |
| `ErrandInfoBar.tsx`           | Due date + progress bar + report link (shared by detail + sealed view).                                                                                                    |
| `ErrandKindContent.tsx`       | The non-sealed kind body (Tasks / Quiz / Habit section) — the detail page's single per-kind dispatch.                                                                      |
| `SealedPreviewBanner.tsx`     | The owner "view as assignee" preview banner (shown inside `SealedErrandView`).                                                                                             |
| `SealedErrandView.tsx`        | The fixed sealed structure (badges, info bar, per-kind sections) with page-owned slots.                                                                                    |

> The list-page Author/Assignee staff filter now lives in the shared
> `components/ui/FilterSelect` (the labelled count-select used on every list page).

## Why the pieces are shared

The sealed view and the editor's read-only sections must look and behave
identically. That is enforced by **sharing the same components**, not by copying
markup:

| Concern          | Single shared component        | Sealed usage vs editor usage                                                                              |
| ---------------- | ------------------------------ | --------------------------------------------------------------------------------------------------------- |
| Create/edit form | `ErrandForm` (`useErrandForm`) | create + edit render the one form; the hook owns state + save.                                            |
| SIMPLE tasks     | `ErrandTaskList`               | sealed: `checkboxEnabled` + `manageable={false}`; edit: both true.                                        |
| Section shell    | `ErrandSection`                | the same card in both paths (the QUIZ card carries no title — `QuizSection`'s header row is the heading). |
| HABIT body       | `HabitSection`                 | sealed passes `sealedFor` (adds the notice); editor omits it.                                             |
| QUIZ body        | `quiz/QuizSection`             | sealed passes `sealed` (hides the quiz picker / link form).                                               |
| Progress bar     | `ErrandInfoBar`                | identical in both.                                                                                        |

**Rule:** if you're about to render a task row, a quiz block, or a habit block a
second way, stop and use the shared component — the models are
`ErrandForm`, `errands/ErrandTaskList`, `errands/HabitSection`, and
`quiz/QuizSection`. (See the "No duplicated form JSX" anti-pattern in
`ARCHITECTURE.md`.)

## The sealed model

A **sealed errand** is one where the viewer is the _assignee but not the owner_
— they can **do** the work (tick tasks, take/retake the quiz, write a proof post)
but cannot **edit** the errand, its checklist, or its quiz. The client-side rules
are single-sourced in `domain/permissions.ts` (mirroring the backend policy):

- `isSealedErrandAssignee` — drives "show the sealed view, hide edit affordances".
- `canPreviewSealedErrand` — the owner (not also the assignee) gets the 👁 preview toggle.
- `canArchiveErrand` — owner or ADMIN only.

The server is the source of truth (403 on the mutating endpoints); these rules
only drive the client UI.

## Invariants

- **No business logic in components.** State + actions live in the controller
  hooks (`useErrandDetailMode`, `useErrandForm`, `useErrandDetail`,
  `useQuizLink`, `useTakeQuiz`); the components render and report events.
- **Permissions live in `domain/permissions.ts`**, not in a component. Components
  receive an already-resolved flag (`sealed`, `canEdit`, `manageable`, …).
- **The "⚑ report" link** uses the errand's `reportPostId` → `/posts/:id`
  (the latest auto-generated report post).

## Pointers

- Full assembly of the detail page: `pages/ErrandDetail.tsx` (controller:
  `useErrandDetailMode`, which composes `useErrandDetail` + `useErrandForm`).
- The sealed/owner-preview permission rules: `domain/permissions.ts`.
- The quiz link + take/retake flow: `components/quiz/QuizSection.tsx` + `hooks/useQuizLink.ts`.

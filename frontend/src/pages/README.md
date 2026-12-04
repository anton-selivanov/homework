# Pages

Route-level container components. Each page is **thin**: it renders presentational
children and delegates all stateful logic (fetching, forms, navigation) to a
controller hook in `hooks/`. A page is at most a few dozen lines of JSX.

## Conventions

- **Title alignment follows whether the page is a sub-page.** A page that lives directly in the side panel / bottom nav (Posts, Schedule, the Admin hub, …) has **no back button** and a **left-aligned** title. A sub-page reached by navigating (list/edit/detail pages under a hub, e.g. `/admin/subjects`, `/admin/users`) has a **back button** (+ the layout selector) and a **center-aligned** title, using the same 3-column top bar as `EditSubject` / `EditUser` (`grid-template-columns: 1fr auto 1fr`: controls left · title centered · action right). The subtitle / tagline must always match the title's alignment (left↔left, centered↔centered) and sit directly beneath it.

- **One file per route.** The filename matches the route component (e.g.
  `PostDetail.tsx` → `/posts/:id`).
- **No data fetching or business logic here.** Logic lives in `hooks/<domain>/use…`.
- **No direct `api/` imports.** All HTTP goes through the controller hook.
- **CSS Modules** colocated: `PageName.module.css` next to `PageName.tsx`.
- **Prefer an icon button in the top/title row.** When a page — or a card /
  section within one — needs an action (save, create, submit), use the shared
  `ui/IconButton` in that area's top bar / title row, not a full-width text
  `ui/Button` dropped at the bottom of the content. If a button belongs to a
  specific area, anchor it to that area's header. The bottom row is for the
  `InlineBanner`; the primary action sits up top. See `EditSubject`,
  `QuizNew`, `PostDetail`.

## Pages → controller hook

> **Route paths live in `components/routes.tsx`** — that file is the single
> source of truth for the route table. This table only maps each page file to
> its controller hook (a mapping `routes.tsx` does not carry). **Do not add
> route paths here** — a second copy is exactly the kind of thing that drifts.

| File                   | Controller hook                                                                                                                          |
| ---------------------- | ---------------------------------------------------------------------------------------------------------------------------------------- |
| `PostsList.tsx`        | `hooks/posts/usePostsPage`                                                                                                               |
| `Favorites.tsx`        | `hooks/favourites/useFavouritesPage` (stars via `hooks/favourites/useFavourite`)                                                         |
| `PostDetail.tsx`       | `hooks/posts/usePostDetailPage`                                                                                                          |
| `PostNew.tsx`          | `hooks/posts/usePostNewPage`                                                                                                             |
| `Schedule.tsx`         | `hooks/occasions/useSchedulePage`                                                                                                        |
| `EditOccasion.tsx`     | `hooks/occasions/useEditOccasionPage` + `useOccasionForm`                                                                                |
| `OccasionDetail.tsx`   | `hooks/occasions/useOccasionDetailPage`                                                                                                  |
| `ErrandList.tsx`       | `hooks/errands/useErrandList` (cards: `errands/ErrandCard`, toolbar: `errands/ErrandListToolbar`)                                        |
| `ErrandDetail.tsx`     | `hooks/errands/useErrandDetailMode` (composes `useErrandDetail` + `useErrandForm`; favourite cluster: `errands/ErrandFavouriteControls`) |
| `QuizList.tsx`         | `hooks/quiz/useQuizList`                                                                                                                 |
| `QuizDetail.tsx`       | `hooks/quiz/useQuizDetail`                                                                                                               |
| `QuizNew.tsx`          | `hooks/quiz/useQuizNew`                                                                                                                  |
| `QuizQuestionEdit.tsx` | `hooks/quiz/useQuizQuestionEdit`                                                                                                         |
| `QuizTake.tsx`         | `hooks/quiz/useTakeQuiz`                                                                                                                 |
| `Search.tsx`           | `hooks/pages/useSearchPage`                                                                                                              |
| `Settings.tsx`         | `hooks/pages/useSettingsPage`                                                                                                            |
| `Admin.tsx`            | (static hub page)                                                                                                                        |
| `AdminSeeds.tsx`       | `hooks/seeders/useSeedPackages`                                                                                                          |
| `AdminSubjects.tsx`    | `hooks/admin/useAdminSubjects`                                                                                                           |
| `EditSubject.tsx`      | `hooks/admin/useEditSubject`                                                                                                             |
| `AdminUsers.tsx`       | `hooks/admin/useAdminUsers`                                                                                                              |
| `EditUser.tsx`         | `hooks/admin/useEditUser`                                                                                                                |
| `AdminLogs.tsx`        | `hooks/admin/useAdminAuditLogs`                                                                                                          |

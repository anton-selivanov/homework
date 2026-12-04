# API

Thin, per-domain HTTP clients in `src/api/`. Every request routes through the
shared `request()` / `upload()` helpers in `http.ts`, which attach the JWT from
the session and normalize failures into `ApiError`. Components and hooks never
call `fetch` directly (enforced by ESLint — only `http.ts` may).

## Modules

| Module        | Resource                                                                                                             |
| ------------- | -------------------------------------------------------------------------------------------------------------------- |
| `auth`        | login / admin password reset                                                                                         |
| `subjects`    | study subjects                                                                                                       |
| `posts`       | study posts                                                                                                          |
| `media`       | post media (upload / delete / alt text)                                                                              |
| `occasion`    | schedule events                                                                                                      |
| `errands`     | staff errands (SIMPLE / QUIZ / HABIT)                                                                                |
| `quiz`        | quizzes + questions                                                                                                  |
| `users`       | staff users (owner / assignee pickers)                                                                               |
| `settings`    | the user's personal settings                                                                                         |
| `audit`       | the admin audit trail (who did what, and when)                                                                       |
| `search`      | cross-domain text search (posts / errands / occasions)                                                               |
| `favourites`  | the viewer's starred items (posts / occasions / errands, paged)                                                      |
| `products`    | the 5-table product rows (`?kind=` filter, optional `?subjectId=` legacy-subject filter) — the re-pointed list reads |
| `assignments` | the 5-table assignments (staff errands, paged)                                                                       |
| `records`     | the 5-table activity records (staff, paged)                                                                          |
| `seed`        | the admin seeder surface (list / run / drop / import / export / delete the individual seeders)                       |

`session.ts` is the one non-HTTP module: the localStorage token/user store
that `http.ts` reads the JWT from.

## Conventions

- **One object per resource**, exported as a plain object of methods
  (e.g. `export const errands = { … }`).
- **Filename matches the exported object name** (`products.ts` → `products`, `errands.ts` → `errands`), so `import { … } from '../api/<name>'` always resolves to the file that exports it.
- **Predictable, grep-able method names** — verb-prefixed, resource-suffixed:
  `get<Plural>` (list all), `get<Singular>ById` (fetch one), `create<Singular>`,
  `update<Singular>`, `delete<Singular>`. Resource-specific sub-actions keep
  their own verb (e.g. `errands.addTask`, `quiz.linkQuiz`).
- **Fetch-by-id contract:** `get*ById` resolves `undefined` when the entity
  does not exist (HTTP 404) and throws `ApiError` for any other failure.
  Implement it with `http.requestOptional<T>` (which owns the 404 handling)
  rather than a try/catch in each module. Call sites render a not-found state
  rather than an error — the idiom is
  `useFetchResource<X | null>(async () => (await api.getX(id)) ?? null, …)`.
  (See `posts.getPostById`, `occasion.getOccasionById`, `errands.getErrandById`,
  `quiz.getQuiz`, `subjects.getSubjectById`.)
- **Types:** request/response types come from the `types/` barrel — including
  the domain payload interfaces (e.g. `ErrandCreatePayload` in
  `types/errand.ts`, `QuizCreatePayload` in `types/quiz.ts`).

# Homework — Frontend

React 19 + TypeScript + Vite single-page app — the frontend of the Homework site.
It talks to the Spring Boot backend over a JSON API (`/api/*`) and manages
study posts, subjects, occasions (calendar), and admin errands.

> **New here?** Start with [`ARCHITECTURE.md`](./ARCHITECTURE.md) — its
> **Documentation Map** (one owner per fact) and **Directory Layout** (a
> one-line map of every `src/` directory) are the entry point; each directory's
> own `README.md` owns the detailed file catalog.

## I want to… (quick map)

Common changes route to one owner — follow the pointer, don't guess. The
authoritative per-file catalog lives in each directory's `README.md`.

| I want to…                                     | Change                                                                             | Where it's owned                                                                                                                       |
| ---------------------------------------------- | ---------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| Add a field to an entity                       | type → api → hook → form UI                                                        | `types/<domain>.ts` · `api/<domain>.ts` · the domain's `use…Form` (the full sequence is the "Developer Workflow" in `ARCHITECTURE.md`) |
| Add a route / page                             | thin page + a controller hook + a route entry                                      | the page's `use…Page` hook (in `hooks/<domain>/`) · `components/routes.tsx` (the route table)                                          |
| Add/edit a form (post, occasion, errand, quiz) | a shared form **component** + a `use…Form` **hook**                                | `components/<domain>/…Form.tsx` · `hooks/<domain>/use…Form.ts` (the contract is in `hooks/README.md`)                                  |
| Add a reusable UI primitive                    | a pure-presentational `ui/` component                                              | `components/ui/` (see `components/ui/README.md`)                                                                                       |
| Add a pure transform / parse / URL builder     | `utils/` (generic), `domain/` (who may do what), `services/` (async orchestration) | the litmus test is "Choosing between utils/, domain/, and services/" in `ARCHITECTURE.md`                                              |
| Handle an API datetime                         | never `Date.toISOString()` — use `localToIso` / `localDateStr`                     | `utils/timezone.ts`                                                                                                                    |

## Tech Stack

| Category  | Technology                                     |
| --------- | ---------------------------------------------- |
| Framework | React 19                                       |
| Language  | TypeScript (strict)                            |
| Build     | Vite 7                                         |
| Routing   | React Router DOM v6                            |
| Markdown  | react-markdown                                 |
| Styling   | CSS Modules                                    |
| Linting   | ESLint (flat config) + TypeScript ESLint       |
| Testing   | Vitest (pure `utils/`, `domain/`, `services/`) |

## Getting Started (5 min)

```bash
npm install     # install dependencies
npm run dev     # start the dev server (Vite HMR)
```

Open the printed URL (default <http://localhost:5173>).

**Full stack in dev:**

```bash
# From the repo root:
./start.sh      # starts backend (port 3001) + frontend (port 5173)
./stop.sh       # stops both
```

**Log in.** Every fresh boot creates an `admin` account (ADMIN) —
`AdminBootstrap` runs regardless of seeding; when no password is configured
(`app.seed.admin.password`) a random one is generated and written to the
backend log on first launch. The dev launcher (`./start.sh`) additionally
enables seeding (D25: seeding is off by default), so the `example` package
creates the demo family on first boot:

| Username  | Role   | Initial password |
| --------- | ------ | ---------------- |
| `parent1` | EDITOR | `changeme`       |
| `parent2` | EDITOR | `changeme`       |
| `kid1`    | READER | `changeme`       |
| `kid2`    | READER | `changeme`       |
| `reader`  | READER | `changeme`       |

To create an account or set / change a password without re-seeding, use the
in-app **Users** admin page (ADMIN login) — accounts a seeder already created
are never touched by re-running it, so this is the supported way to reset one.

**Run the test suite:**

```bash
npm test        # all tests, once
npm run test:watch  # watch mode
npx vitest run src/utils/commentThreads.test.ts  # single file
```

**Key entry points:**

| File                          | What it is                                                                                        |
| ----------------------------- | ------------------------------------------------------------------------------------------------- |
| `src/App.tsx`                 | Providers + `<BrowserRouter>` + `AuthGate` (the route table lives in `src/components/routes.tsx`) |
| `src/context/UserContext.tsx` | Auth context object + `useUser()` (the stateful provider is `src/context/UserProvider.tsx`)       |
| `src/api/http.ts`             | Fetch wrapper (auth header, error handling)                                                       |
| `ARCHITECTURE.md`             | Route table, conventions, data-flow diagrams                                                      |

## Scripts

| Command              | Purpose                                  |
| -------------------- | ---------------------------------------- |
| `npm run dev`        | Start the Vite dev server                |
| `npm run build`      | Type-check (`tsc -b`) + production build |
| `npm run lint`       | Run ESLint across the project            |
| `npm run preview`    | Serve the production build locally       |
| `npm test`           | Run the Vitest test suite once           |
| `npm run test:watch` | Run tests in watch mode                  |

## Dev tooling (in-app guide)

The in-app guides (User / Admin / Developer) ship as seed packages carrying
real screenshots. The pipeline:

| Step | Script                        | What it does                                                                                                        |
| ---- | ----------------------------- | ------------------------------------------------------------------------------------------------------------------- |
| 1    | `capture.mjs` (this dir)      | Screenshots the running app per role — needs the dev stack up + the `example` seeder applied: `node capture.mjs`    |
| 2    | `build-guide.mjs` (repo root) | Assembles the three guide packages from those screenshots: `node build-guide.mjs`                                   |
| —    | `verify.mjs` (this dir)       | Quick role-based smoke check — loads key pages as READER / EDITOR / ADMIN and prints each page's title + first text |

All three read their endpoints from env with dev defaults: `APP_BASE`
(default `http://localhost:5173`), `API_BASE` (default
`http://localhost:3001/api`), and `SHOTS_DIR` (default `/tmp/guide-shots` —
the same variable `build-guide.mjs` reads). `capture.mjs` also honours
`GUIDE_ADMIN_USER` / `GUIDE_ADMIN_PASS` (defaults `admin` / `111111`) and
`GUIDE_READER_PASS` / `GUIDE_EDITOR_PASS` (default `changeme`, the `example`
seeder's password) — adjust them to match your dev accounts.

## Environment

Configuration lives in `.env` (git-ignored; copy from `.env.example` if
present). Relevant to the frontend:

| Variable       | Example                 | Purpose                              |
| -------------- | ----------------------- | ------------------------------------ |
| `VITE_API_URL` | `http://localhost:3001` | Backend origin used by the dev proxy |

All API calls are made against the relative base `/api` (see
`src/api/http.ts`). In development the Vite dev server proxies `/api` and
`/uploads` to the backend; in production Nginx does the same (see
`nginx.conf`), so no absolute URL is required at runtime.

## Project Layout

The app is organized into thin layers — `api/` (HTTP, one module per domain),
`components/` (presentational UI), `hooks/` (stateful logic), `pages/`
(route-level containers), `context/` (app-wide state), plus `domain/`,
`services/`, `types/`, `utils/` (pure logic) and `styles/` (tokens).

The canonical layout, conventions, and data-flow diagrams live in
[`ARCHITECTURE.md`](./ARCHITECTURE.md); each directory also carries its own
`README.md` with the local rules.

## Production Build

```bash
npm run build   # outputs static assets to dist/
```

In production the `dist/` output is served by Nginx (multi-stage Docker build,
see `Dockerfile`), which also reverse-proxies `/api` and `/uploads` to the
backend.

> **Case-sensitive build:** the Docker build runs on **Linux (case-sensitive)**
> even when you develop on macOS (case-insensitive). A `./Foo.module.css` import
> only resolves if the file is _exactly_ `Foo.module.css`. Name CSS modules to
> match the component (PascalCase) and keep the import case identical — a
> mismatch builds fine locally but fails on the VM (see `DEPLOYMENT.md`).

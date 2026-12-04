# Homework - Project Agents Documentation

## Project Overview

**Name:** Homework
**Description:** A little site for easy homework: posts, subjects, calendar events, practice (errands), quiz pools, and user authentication. Built with a Spring Boot backend and a React/TypeScript frontend.
**Version:** 1.0.0

### Why this exists (project goals)

**Positioning:** Not a publishing site — a shared classroom. Publishing broadcasts
information once; here content is only the *input* of a learning loop:

```
teach → structure → schedule → practice → check → repeat
```

The goal is to make education easier and more efficient for a small group of users and the
community they live in (up to ~1000 read-only classmates) by bringing the following
into their study life:

| Element | How the project delivers it |
| --- | --- |
| **Memory** | Quiz pools are durable, reusable question banks with scores — what users have practiced and tested accumulates over months instead of evaporating into a chat app or a one-time reading. |
| **Reuse** | Posts (markdown + media) and quiz pools are building blocks: written once, reused across errands, posts, and future terms. |
| **Reinforcement** | Errands (HABIT / QUIZ / SIMPLE) turn passive reading into active practice; QUIZ errands are auto-graded, so the learner gets feedback and the material is repeated on schedule. |
| **Structure** | Subject hierarchy (parent/child) plus parent/kid visibility shapes material into a curriculum scoped to each person, not a firehose of articles. |
| **Organisation** | Calendar occasions place learning into real time — what happens this week — so it is followed instead of merely available. |
| **Help / enrichment** | A few EDITORs (core administrators) build the content; the whole community reads and practices it with one low-friction login. The cost of enrichment is paid by a few and received by many — community support. |

**One-liner:** *A publishing site gives people information once. This site gives a
set of learners and their community a shared classroom that structures their knowledge,
schedules their learning, tests and scores them, and repeats — so education
compounds instead of evaporating.*

For users: "It's not a place where we *read* about schoolwork — it's a place where
learners and administrators engage in learning together: the administrator structures the material, the
learner practices it on schedule, gets checked, and keeps the streak. The site does
the remembering so the people don't have to."

---

## Agent Guidelines

> **IMPORTANT — File Writing Constraint:**
> Do NOT use `execute_command` to write files via multiline shell strings (e.g., `cat > file << 'EOF' ... EOF`, `echo "..." >> file` with many lines, `printf` with long multi-line content, heredocs, or any command that embeds more than ~12 lines of content).
> This environment cannot reliably translate long multiline strings from Cline to the command line — lines are silently dropped and the operation stalls.
>
> **Rule of thumb:**
>
> - Adding or modifying **≤ 12 lines** → `replace_in_file` (SEARCH/REPLACE) is fine.
> - Adding or modifying **> 12 lines** or creating a new file → use **`write_to_file`** with the complete file content.
> - Never use `execute_command` with heredocs, `cat >`, `echo >>`, or similar to create/write file content beyond a dozen lines.

---

## Documentation

Where to look, and which file is the **single source of truth** for each fact.
When a fact appears in more than one place, the **Owner** is authoritative —
the others are pointers and must not drift.

| Doc                        | Scope     | Owns                                                                                                                        |
| -------------------------- | --------- | --------------------------------------------------------------------------------------------------------------------------- |
| `AGENTS.md` (this file)    | Whole repo| Project goals, roles/permissions, deployment target, config, scripts, this documentation map                                 |
| `backend/ARCHITECTURE.md`  | Backend   | Data model, service layout, API conventions, media self-heal, audit logging, auth                                            |
| `frontend/ARCHITECTURE.md` | Frontend  | Directory layout, route table, hooks catalog, conventions, ADRs, anti-patterns                                               |
| `frontend/README.md`       | Frontend  | Getting started, scripts, tech stack (pointer to `ARCHITECTURE.md`)                                                          |
| `DEPLOYMENT.md`            | Ops       | Docker Compose, Nginx proxy, one-click/remote deploy, troubleshooting                                                        |
| `docs/DATA_MODEL.md`       | Data model| **The 5-table + product-kinds model — the spec / ADR.** The model the backend implements; `backend/ARCHITECTURE.md` owns the operational view and must not copy its tables |
| `src/*/README.md` (frontend) | Per-directory | Local rules + file catalogs for that directory; its architecture pointers defer to `frontend/ARCHITECTURE.md`            |

Rules of thumb:

- **Architecture & conventions** → the two `ARCHITECTURE.md` files. Don't copy
  their tables into `AGENTS.md` or a `README.md` — link to them instead.
- **The data model (5-table + product-kinds)** → `docs/DATA_MODEL.md` is the spec / ADR;
  `backend/ARCHITECTURE.md` owns the operational view. Neither the table list
  nor the kind list is duplicated anywhere else.
- **How to deploy / ops** → `DEPLOYMENT.md`.
- **A directory's files/rules** → that directory's own `README.md`.

---

## Deployment Target

- **Environment:** Ubuntu VM on macOS host with Docker daemon (Docker Desktop or Docker Engine)
- **Scale:** ~3 core users + less than 1000 classmates (read-only guests)
- **Access Model:** Public login page for unauthenticated users; authenticated read/write access for authorized users only. Non-authenticated visitors see only the login page.
- **Deployment Method:** Docker Compose (only supported production method)

---

## Quick Start

```bash
# Development (macOS host)
./start.sh   # Start both backend and frontend
./stop.sh    # Stop running services

# Or manual dev start
cd backend && mvn spring-boot:run    # Backend on port 3001
cd frontend && npm run dev            # Frontend on port 5173

# Production (Ubuntu VM)
chmod +x deploy.sh
./deploy.sh   # One-click deploy
```

---

## Tech Stack

### Backend

| Category | Technology |
| --- | --- |
| Framework | Spring Boot 3.5.16 |
| Language | Java 25 |
| Build Tool | Maven |
| Database | PostgreSQL |
| DB Host:Port | localhost:5432 |
| DB Name | appdb |
| ORM | Hibernate / JPA |
| Security | Spring Security + JWT |
| Serialization | Jackson (JSR310) |
| Mapping | MapStruct (carrier row↔DTO); DTOs are Java records (no Lombok) |
| API Port | 3001 |

### Frontend

| Category | Technology |
| --- | --- |
| Framework | React 19 |
| Language | TypeScript 5.9 |
| Build Tool | Vite 7 |
| Routing | React Router DOM v6 |
| Markdown | react-markdown + remark-gfm |
| Styling | CSS Modules |
| Linting | ESLint + TS ESLint |
| Formatting | Prettier |
| Dev Port | 5173 (default) |

---

## Deployment Infrastructure

### Files

| File | Purpose |
| ------ | --------- |
| docker-compose.yml | Service orchestration (db, backend, frontend) |
| backend/Dockerfile | Multi-stage Spring Boot build to JRE runtime |
| frontend/Dockerfile | Multi-stage React build to Nginx serve |
| frontend/nginx.conf | SPA routing + API proxy to backend |
| .env.example | Template for environment variables |
| deploy.sh | Automated one-click deployment script |

### Services (docker-compose.yml)

| Service | Image | Port (Host to Container) | Purpose |
| --------- | ------- | -------------------------- | --------- |
| db | postgres:16-alpine | env:-5432:5432 | Database with schema init |
| backend | built from backend/Dockerfile | 8081:8080 | Spring Boot API |
| frontend | built from frontend/Dockerfile | 80:80 | Nginx + React SPA |

### Network Topology

Public Internet to port 80 (frontend nginx reverse proxy):

- api/ proxied to backend:8080/api/
- uploads/ proxied to backend:8080/uploads/
- all other paths served as static files from React build

Backend and database are not directly accessible from the internet. All API access goes through the frontend Nginx reverse proxy.

### Quick Deploy

One-click deploy (generates .env, builds, starts):

```bash
./deploy.sh
```

Manual deploy:

```bash
cp .env.example .env
# Edit .env - set DB_PASSWORD and JWT_SECRET
docker compose build --pull
docker compose up -d
```

### Docker Compose Management

```bash
docker compose up -d              # Start all services
docker compose down               # Stop all services
docker compose logs -f            # View all logs
docker compose logs -f backend    # View backend logs only
docker compose ps                 # Check service status
docker compose build --pull       # Rebuild with latest images
```

---

## Backend Architecture

> **Single source of truth for backend internals:** `backend/ARCHITECTURE.md`
> owns the data model, the service/package layout, the API conventions, the
> media self-heal rules, audit logging, and the auth details. The 5-table +
> product-kinds data model itself is specified in `docs/DATA_MODEL.md` (spec / ADR).
> This file keeps only the high-level map below and intentionally does
> **not** duplicate the endpoint and schema tables (that duplication is what
> let them drift). The always-current API reference is the live Swagger UI at
> `/swagger-ui/index.html`.

### Domains

The backend serves the wire-level resource domains below, each following
`controller → service → (5-table source/writes)`. All of them are backed by
the 5-table + product-kinds model (see `docs/DATA_MODEL.md`) — the wire contract is
unchanged, the storage is not:

| Domain | Controller(s) | Base path | Notes |
| --- | --- | --- | --- |
| Authentication | AuthController | `/api/auth` | login (public), admin password reset (ADMIN) |
| Posts | PostController, PostMediaController | `/api/post`, `/api/post/:id/media` | CRUD + media upload/alt/delete |
| Subjects | SubjectController | `/api/subject` | CRUD + name search + parent/kid visibility |
| Occasions | OccasionController | `/api/occasion` | calendar events, start/end window validation |
| Errands | ErrandController, ErrandTaskController, ErrandQuizController, ErrandHabitController | `/api/errand` | core CRUD + SIMPLE/QUIZ/HABIT sub-resources; staff-only |
| Quiz pools | QuizController | `/api/quiz` | reusable question banks + questions; staff-only |
| Settings & users | SettingsController, UserController | `/api/settings`, `/api/user` | personal settings; staff lookup (EDITOR+); admin account list/create/update (ADMIN) |
| Audit log | AuditLogController | `/api/audit` | the append-only audit trail, read-only, admin review (ADMIN); `/api/audit/actions` serves the filter vocabulary |
| Search | SearchController | `/api/search` | cross-domain read-only search over posts, occasions, errands (errand results staff-only) |
| Favourites | FavouriteController | `/api/favourites` | the viewer's starred posts/occasions/errands in starred order, paged (the starred set is written via the settings endpoint's `favouriteIds`) |
| 5-table reads | ProductController, AssignmentController, RecordController | `/api/product`, `/api/assignment`, `/api/record` | paged raw 5-table row reads (`?kind=` / `?event=` / `?assignee=` filters, the `legacy/{id}` bridge reads); assignments and records are staff-only — the surface the frontend pages read from |
| Seeders | SeedController | `/api/seed` | the admin seeder surface (ADMIN only): the individual seeders (self-contained JSON packages) — list / run / drop / import / export / create / copy / rename / delete, the capture toggles that build a seeder out of live entities (`/packages/{id}/toggle` + `/members`), and the admin's single "active" editable seeder (`/seed/active`); a run CLAIMS the rows in `specs.seed`, a drop removes exactly that seeder's content |

Write access on content domains requires `EDITOR`+; `READER` is read-only; the
errand and quiz-pool domains are staff-only (READER and guests are rejected).

### Package layout

```text
com.homework
├── (root)           # StartupOrder — the boot-time step ordering constants
├── config/          # @Configuration + @ConfigurationProperties (+ ProductKindsBootstrap, which registers the product kinds)
├── controller/      # REST controllers (thin; one per resource)
├── dto/             # request/response records, grouped by domain: account/ assignment/ audit/ auth/ common/ domain/ errand/ error/ occasion/ paging/ post/ product/ query/ quiz/ record/ search/ seed/ subject/ user/
├── entity/          # the 5-table JPA entities (Person, Product, Assignment, Record, Media)
├── carrier/         # the carrier POJOs for the legacy wire shapes (ContentBase, Post, Errand, ErrandTask, Subject, Quiz, QuizQuestion, User) + the Role / ErrandKind / QuizQuestionType / ScorerStrategy enums
├── exception/       # BusinessException hierarchy, ApiErrorWriter, GlobalExceptionHandler
├── mapper/          # MapStruct carrier<->DTO mappers
├── migration/       # boot-time schema migrations + idempotent installers (JdbcTemplate; ordering via the root StartupOrder; gated by app.migration.enabled)
├── repository/      # Spring Data repositories
├── security/        # JwtService, TokenAuthenticationFilter, CurrentUser, RolePolicy, SubjectAccess, ErrandSeal
├── seed/            # seeding: DataInitializer (boot runner, gated) + SeedPackagesStore (the seeder files) + SeedService (per-seeder run/drop) + SeedDrop (the FK-safe drop cascade) + SeedCaptureService (build a seeder out of live entities) + SeedActiveService (the one active editable seeder) + SeedAdminService (audited create/copy/rename/delete) + SeedZipArchive (zip pack/unpack + file-tree ops) + one seeder per domain; errand/ sub-resource seeders
├── service/         # business logic, grouped by domain — see backend/ARCHITECTURE.md
│   └── account/ awareness/ audit/ assignment/ errand/ occasion/ post/ product/ quiz/ record/ search/ storage/ subject/
├── util/            # framework helpers (AfterCommit, Json, Maps, Paging, PartialUpdate, InstantDeserializer); markdown/ (CrossLinks, MarkdownMedia, PostContentAnalyzer, ReGrammar)
└── productkinds/             # the product-kinds registry: Kind<T> + spec records (PostSpec, OccasionSpec, SubjectSpec, QuizSpec, QuestionSpec, TaskSpec, AnswerSpec, ProofSpec), the ProductTypeRegistry, SpecValidator (D22)
```

### Endpoints

Every resource follows the same convention: `GET` (list / by-id) for reads,
`POST` create, `PUT` partial update, `DELETE` remove (returns `204`). All reads
and writes require an authenticated JWT; writes additionally require `EDITOR`+
(the errand and quiz-pool domains reject `READER` and guests entirely).

The per-endpoint list is deliberately **not** kept here — it lives in the live
Swagger UI (`/swagger-ui/index.html`) and in `backend/ARCHITECTURE.md` (API
conventions), so it cannot drift from the code.

### Services

Business logic lives under `service/`, grouped by domain (`account`,
`awareness`, `audit`, `assignment`, `errand`, `occasion`, `post`, `product`,
`quiz`, `record`, `search`, `storage`, `subject`). The
class-level catalog and the cross-service call graph are owned by
**`backend/ARCHITECTURE.md`** — the single source of truth — so this file does
not duplicate that list (it would only drift).

`config/` holds the Spring wiring (Security/Jackson/Jpa/WebMvc configs, the
`@ConfigurationProperties` classes for `app.storage.*`, `app.cors.*`, `app.jwt.*`,
`app.seed.*`); `security/` holds `JwtService`,
`TokenAuthenticationFilter`, `CurrentUser`, `RolePolicy`, and `SubjectAccess`.
Details live in `backend/ARCHITECTURE.md`.

### First-boot Seeding (com.homework.seed)

**Seeding is OFF by default** (D25): the app launches without creating any seed rows —
the auto-seeding runner (`DataInitializer`, the one bean still marked
`@SeedComponent`, a `@Component` conditional on `app.seed.enabled`) exists only while
`app.seed.enabled=true`. The dev launcher (`start.sh`) opts in; production (Docker)
stays bare unless `APP_SEED_ENABLED=true`. The seeders, `SeedPackagesStore` and
`SeedFlagStamper` are plain inert components: created in every environment, invoked only
by the boot runner or the admin's per-seeder surface below.

**The seed data IS the seeders** — the self-contained JSON packages under
`resources/seed/`, split into `public/` (`example`, `math-quiz`, `english-quiz`, `user-guide`, `admin-guide`, `developer-guide` — committed to git and shareable) and `private/` (core / credential seeders, kept out of git). Each package
carries the sections it seeds (accounts, subjects, posts, the optional book, occasions,
errands, quiz pools, and the mechanics — comments on a post, a task/habit's hand-written
proof, and the errand autoreports) and is a single run / drop unit; the rules for
applying the data live in the seeder classes. A package may also carry **media**
(`data.media`: a token, a package-relative file path, and alt text) — media is stored as
**real files** next to the package (`<id>/media/<file>`, not a base64 copy), so a
media-bearing package is an inspectable archive: a readable `package.json` plus its media
files. The `MediaSeeder` reads each file and stores it as a real ownerless `media` row
(D27) linked to the referencing post, and resolves a post body's `@media:<token>@`
placeholder to an `![alt](url)` image, so a seeded page carries real pictures the way an
uploaded one does (and the read-path integrity self-heal keeps them). A media-bearing
package is a **directory** `<id>/package.json` + `<id>/media/...` (media-less packages
stay a flat `<id>.json`); the admin's export packs a media package into a `.zip` and
import unpacks it back into a directory. The three guide seeders (`user-guide`, `admin-guide`,
`developer-guide`) are the in-app guides — each an interlinked book of pages: the User and
Admin guides carry screenshots of the running app, the Developer guide is a code-focused
reference (architecture, the 5-table model, the API, auth, media, seeders, the frontend,
deployment). All three are generated by the repo `build-guide.mjs` from prose + captured
screenshots. Every seeder is
idempotent (create-only — safe to leave seeding enabled across restarts) and
person-first: seeded accounts land in `person` directly (no mirroring).

When enabled, `DataInitializer` runs **every seeder** in the store (file-name order),
each through the shared `SeedService.run(pkg, packageDir)`: the package's sections seed in
one transaction, then the rows are **claimed in `specs`** — the `SeedFlagStamper`
stamps `specs.seed = {origin, file}` on the seeded `product` rows (post base rows:
posts / occasions / errand bases, subjects, quizzes, questions) and on the seeded
errands' `assignment` rows, with that seeder's `{origin, file}`.

**Admin seeder surface:** that flag is the marker the per-seeder run/drop matches on.
`/api/seed` (ADMIN only, `SeedController`) lists the seeders with their live
state — `seededRows` (the flagged content rows a drop would remove) and `seededUsers`
(the seeder's accounts that already exist; accounts are never flagged or dropped, so
presence IS their seeded state) — and runs / drops / imports / exports the individual
seeders, plus the admin's create / copy / rename / delete of seeder files (audited
`SEED_CREATE` / `SEED_COPY` / `SEED_RENAME` / `SEED_DELETE`, owned by `SeedAdminService`
— the single place that pairs a file change with its audit record). A per-seeder run
CLAIMS its content — the matching rows are (re-)stamped with that seeder's flag even
when they already carry an older flag — so the seeder's drop and its "seeded" state see
exactly its rows. Runs and drops are audited (`SEED_RUN` / `SEED_DROP`) and idempotent,
and work in any environment (production included). The seeders themselves live in the
runtime folders `app.seed.public-dir` / `app.seed.private-dir` (default
`data/seed-packages/public` and `data/seed-packages/private`, outside the
served media space — never publicly readable; the zip pack/unpack and the file-tree
recursion live in `SeedZipArchive`): on first boot the built-in classpath templates are
copied into it if missing (`SeedPackagesStore.provisionBuiltins`), and a local-only
seeder (e.g. `core` — real accounts + password hashes, gitignored) may also sit
there. The Seeds admin page (route `/admin/seeds`, linked from the 👑 Admin hub) is the
UI for that surface.

**Seeder capture (build a seeder out of live entities):** the admin's "bush" surface —
`POST /api/seed/packages/{id}/toggle` (add / remove one entity: post / subject /
occasion / quiz / errand / user) and `GET /api/seed/packages/{id}/members` (the
membership set), implemented by `SeedCaptureService`. Toggling an entity in captures
it as a **snapshot** (its seed shape, references resolved to **names**) plus its
forward closure (the subjects / users / quiz it points at); toggling it out removes the
entry and prunes any forward-closure member no remaining entity still references. Media
is never captured — a captured seeder is a snapshot, not a link; only one seeder is the
**active** editable target at a time (`GET/PUT /api/seed/active`, `SeedActiveService`),
stored in the admin's `person.settings.activeSeederId`. Capture / active changes are
audited (`SEED_ADD` / `SEED_REMOVE` / `SEED_ACTIVE`).

`seed/test/all-kinds.json` is the product-kinds registry test seed (one product row per
kind, validated by `ProductKindsSeedTest`); the seeders never read it.

### Key Backend Details

- Auth: JWT (Bearer) issued at login; roles ADMIN ⊃ EDITOR ⊃ READER; READER is read-only
- Authorization: `@PreAuthorize` via `RolePolicy`; parent/kid visibility via `SubjectAccess`
- File uploads: `backend/uploads/`, served through the Nginx proxy; max 5GB/file
- Timezone: UTC (ISO-8601 on the wire)
- Media integrity: self-heals on read (Rules A/B, `MediaIntegrityService`); orphan files removed at startup (Rule C, `app.media.cleanup-orphan-files`)
- Full data model, API conventions, audit logging, and auth details: `backend/ARCHITECTURE.md`

---

## Frontend

React 19 + TypeScript + Vite SPA (`frontend/`), CSS Modules for styling, all
HTTP through `src/api/` against the relative `/api` base.

> **Single source of truth for frontend internals:** `frontend/ARCHITECTURE.md`
> owns the directory layout, the **route table**, the conventions, the hooks
> catalog, the data-flow diagrams, and the media-content ADR. This file
> intentionally does **not** duplicate any of that (routing, pages, components,
> hooks, utils, or types) to avoid drift.

Cross-cutting rules that affect how any agent writes frontend code:

- Import types only from the `../types` barrel — never from a per-domain file.
- All HTTP goes through `src/api/<domain>.ts` (via `api/http.ts`); no inline `fetch`.
- Never `Date.toISOString()` for API datetimes — use `utils/timezone.ts` (`localToIso` / `localDateStr`).
- The first two are **enforced by ESLint** (`frontend/eslint.config.js`); the rest are conventions.

---

## Application Roles & Permissions

| Role | Description | Access Level |
| --- | --- | --- |
| ADMIN | Full system admin | All ops, admin pw reset |
| EDITOR | Content editor | Create/edit posts, events |
| READER | Read-only user | View content only |
| Guest (no login) | Unauthenticated visitor | Login page only |

### Access Control Matrix

| User Type | View Home | Browse Posts | Read Posts | Write Posts | Admin Panel |
| ----------- | ----------- | ------------- | ------------ | ------------- | ------------- |
| Guest (no login) | Login page | no | no | no | no |
| READER | yes | yes | yes | no | no |
| EDITOR | yes | yes | yes | yes | no |
| ADMIN | yes | yes | yes | yes | yes |

---

## Configuration

### Backend (application.properties)

| Setting | Value |
| --- | --- |
| Server port | 3001 |
| DB URL | postgresql://localhost:5432/appdb |
| DB User/Pass | postgres / postgres |
| HikariCP max pool | 10 |
| HikariCP min idle | 2 |
| HikariCP idle timeout | 300000ms |
| HikariCP conn timeout | 20000ms |
| HikariCP max lifetime | 600000ms |
| Max upload size | 5GB |
| Static resources | classpath:/static/ file:uploads/ |
| Cache period | 86400s (1 day) |
| Timezone | UTC |
| ddl-auto | none |

### Backend (Docker `.env` — deploy-time)

| Variable | Value | Purpose |
| --- | --- | --- |
| DB_HOST | localhost | Database host |
| DB_PORT | 5432 | Database port |
| DB_USER | postgres | Database user |
| DB_PASSWORD | postgres | Database password |
| DB_NAME | appdb | Database name |
| SERVER_PORT | 3001 | Backend server port |

### Frontend (`.env`)

| Variable | Value | Purpose |
| --- | --- | --- |
| VITE_API_URL | <http://localhost:3001> | Vestigial — the app uses a relative `/api` base (`src/constants/api.ts`); the Vite dev proxy / Nginx route it to the backend |

---

## Data Flow

### Authentication Flow

1. User logs in via Login component
2. API returns JWT token in response
3. Token stored in localStorage as token
4. UserContext provides user state globally
5. API client attaches token to requests as Authorization: Bearer header

### Post Creation Flow

1. User creates a post on the PostNew page (`/posts/new`, EDITOR+; controller `hooks/posts/usePostNewPage`)
2. Media handled by `usePostMediaManager` (delegates to useMediaUpload + usePostMedia)
3. Markdown content stored in the `content` field
4. Post saved via PostController API
5. Displayed via PostCard on home page

### Calendar Event Flow

1. Occasions fetched from OccasionController (/api/occasion)
2. Displayed in WeeklyGrid component
3. Edit via EditOccasionPage
4. Stored with TIMESTAMPTZ columns as ISO-8601 strings

---

## File Uploads

- Media stored in backend/uploads/media/ (legacy uploads/images/ also served)
- Served as static resources via file:uploads/ mapping
- Max file size: 5GB
- Media URL normalization via `utils/media/mediaUrl.ts` (normalizeUrl)

---

## Security Notes

- JWT token-based authentication
- Role-based access control (ADMIN, EDITOR, READER)
- Spring Security in SecurityConfig
- CORS enabled via SecurityConfig (driven by app.cors.allowed-origins)
- Password hashing in SecurityConfig
- JWT issued via `app.jwt.*` config; expiry governed by `app.jwt.expiration-hours`
- Password reset: admin accounts set/change a user's password via the user-management endpoints (`POST /api/user` to create with a password, `PUT /api/user/{id}` with an optional password). The legacy `POST /api/auth/admin/reset-password` endpoint still exists (ADMIN) but is no longer used by the frontend (the standalone reset page was removed — reset now lives on the Users → edit page); the `password.resetToken` / `password.resetTokenExpiry` keys on the `person` row are reserved for a future self-service reset flow (not yet implemented)
- Admin user management: `GET /api/user/all`, `POST /api/user`, `PUT /api/user/{id}` are ADMIN-only (list/create/update any account; username is immutable on update); the staff picker `GET /api/user` remains EDITOR+
- Unauthenticated visitors have no role and receive `401` on all `/api` endpoints (they only see the login page)

---

## Development Notes

- Database: Manual schema from schema.sql, ddl-auto=none
- Data Seeding: com.homework.seed package; seeders = self-contained JSON packages under `resources/seed/`, split into `public/` (committed to git, e.g. `example`, the guides, the quiz pools) and `private/` (kept out of git, e.g. the core seeder) (a media-bearing seeder is a `<id>/` directory — `package.json` + `media/`; media-less ones are a flat `<id>.json`) (+ `seed/test/` product-kinds test seed, never seeder-read). Boot seeding OFF by default (D25) — `app.seed.enabled=true` opts in (`start.sh` does for dev) and runs every seeder in the store through `SeedService.run(pkg, packageDir)`; seeded rows are claimed `specs.seed = {origin, file}` by `SeedFlagStamper`; the admin runs/drops/imports/exports/creates/copies/renames/deletes individual seeders, moves one between the public/private folders, and captures live entities into them via `/api/seed` (ADMIN — `SeedController` + the Seeds admin page at `/admin/seeds`), the seeder files living in the runtime folders `data/seed-packages/public` + `data/seed-packages/private` (new / imported seeders default to private) — export packs a media package into a `.zip`, import unpacks one
- Frontend: CSS Modules, TS strict mode
- Build target is case-sensitive Linux: every relative import (esp. `*.module.css`) must match the file's exact case — macOS dev (case-insensitive) hides mismatches that break the Docker build
- Markdown: react-markdown + remark-gfm
- Vite: Fast dev server + optimized builds
- Logging: DEBUG for com.homework, org.springframework.web, org.hibernate.SQL

---

## Project Scripts

| Script | Location | Purpose |
| --- | --- | --- |
| start.sh | Root | Start both backend and frontend (dev) |
| stop.sh | Root | Stop running services (dev) |
| deploy.sh | Root | One-click Docker Compose deploy (prod) |
| reset-users.sh | Root — *local-only (gitignored, not in the public repo)* | Reset/create user login + password directly in Postgres (no app launch) — the out-of-band recovery hatch; in-app: admin sets passwords via the Users page |
| deploy-remotely.sh | Root — *local-only (gitignored, not in the public repo)* | Ship the source to a personal remote host over SSH (config in `deploy-remotely.config`) |

## Build & Run Commands

### Backend (Maven)

```bash
# Build
mvn clean package

# Run
mvn spring-boot:run

# Test
mvn test
```

### Frontend (npm)

```bash
# Install dependencies
npm install

# Development server
npm run dev

# Build production
npm run build

# Lint
npm run lint

# Preview production build
npm run preview

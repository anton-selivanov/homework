# `seed` — seed packages (seeders)

Seed content is a set of **seeders**: self-contained JSON packages under
`resources/seed/`, split into `public/` (`example`, `math-quiz`, `english-quiz`, `user-guide`, `admin-guide`, `developer-guide` — committed to git) and `private/` (the family / credential seeders, kept out of git). The admin
lists / runs / drops / imports / exports them through the ADMIN-only
`/api/seed` surface (`SeedController`), creates / copies / renames / deletes
seeder files (audited, via `SeedAdminService`), and builds a seeder out of live
entities — the capture toggles (`SeedCaptureService`) writing to the admin's single
**active** editable seeder (`SeedActiveService`). A seeder run seeds only
the sections its package carries, inside one transaction, and **CLAIMS** the rows in
`specs.seed` (the seeder's own `{origin, file}`), so a drop removes exactly that seeder's
content.

Boot seeding (D25: the app launches WITHOUT seeding) is opt-in via
`app.seed.enabled=true` (the dev launcher `start.sh` opts in): the `DataInitializer`
runner (the only bean gated by `@SeedComponent`) then runs **every** seeder in the
packages store (file-name order) through the same `SeedService.run(pkg, packageDir)` path.

> The full design — the data model, the seed / drop semantics, the boot ordering — is
> owned by [`../../ARCHITECTURE.md`](../../../../../../ARCHITECTURE.md). This README only
> lists the package and its local rules.

## Layout

| File                         | Role |
| ---------------------------- | ---- |
| `DataInitializer`            | The boot-time entry point (an `ApplicationRunner`, the only bean gated by `@SeedComponent` / `app.seed.enabled`): runs every seeder in the packages store through `SeedService.run(pkg, packageDir)`. Runs at `StartupOrder.SEED`, before the Rule C orphan-file cleanup. |
| `SeedService`                | The per-seeder runtime seed / drop: `run(SeedPackage)` seeds the package's sections in dependency order (one transaction → `specs.seed` claim with the package's id) and audits; `drop(id)` delegates the cascade to `SeedDrop` and audits it (only when rows were removed); `seededRows` / `seededUsers` report a seeder's live seeded state. |
| `SeedDrop`                   | The drop cascade: removes the flagged content in FK-safe order (questions → errands → quizzes → posts/occasions → subjects), each domain service owning its row's removal; the match sets are read through `ProductStore` / `ErrandSource` (the seed layer never touches the tables). |
| `SeedFlagStamper`            | Claims a seeder's rows: stamps `specs.seed` (a `SeedFlagSpec`) on the seeded `product` and `assignment` rows so the admin drop can match them. A run re-flags rows that already carry an older flag. |
| `SeedFlagSpec`               | The `specs.seed` flag shape (`origin`, `file`) — the single canonical shape the stamper writes and the drop reads back. |
| `SeedCaptureService`         | The "bush" capture surface: `add` / `remove` / `members` — toggle one live entity (post / subject / occasion / quiz / errand / user) into / out of a seeder as a **snapshot** (references resolved to names) plus its forward closure; removing prunes any forward-closure member no remaining entity still references. Media is never captured. |
| `SeedActiveService`          | The admin's single **active** editable seeder (the target of the capture toggles): read / set / clear, stored in the admin's `person.settings.activeSeederId` (preserved, not clobbered, by a personal-settings save). |
| `SeedAdminService`           | The admin's seeder file operations — create / copy / rename / delete / move-scope — the single place that pairs a `SeedPackagesStore` file change with its audit record (`SEED_CREATE` / `SEED_COPY` / `SEED_RENAME` / `SEED_MOVE` / `SEED_DELETE`). |
| `SeedZipArchive`             | Pure file I/O, no seed semantics: the zip pack/unpack (the export/import archive format, unsafe entry paths rejected) + the tree move/copy/delete + the classpath provisioning copy. |
| `SeedPackagesStore`          | The seeder store: the seeders across the `app.seed.public-dir` / `app.seed.private-dir` folders — a flat `<id>.json` or a packaged `<id>/` (`package.json` + `media/`) — (list / get / save / delete / export / import / create / copy / rename / move-scope); export packs a packaged seeder into a `.zip`, import unpacks one (both through `SeedZipArchive`); new / imported seeders default to the private folder; provisions the built-in templates (flat + packaged) into their matching folder on first boot. |
| `SeedPackage` / `SeedData`   | The seeder shape (id, name, description, data) and the data sections (`UserSeed`, `SubjectSeed`, `PostSeed`, `OccasionSeed`, `ErrandSeed`, `BookSeed`, `QuizPoolSeed`, …). |
| `SeedComponent`              | The annotation that gates a bean on `app.seed.enabled` (only `DataInitializer` carries it). |
| `UserSeeder`                 | Creates a package's accounts (person-first, create-only; existing accounts and their passwords are never touched). |
| `SubjectSeeder`              | Seeds a package's study subjects (idempotent by name). |
| `PostSeeder`                 | Seeds a package's sample posts (idempotent by title). |
| `BookSeeder`                 | Seeds the linked "book": creates the pages, then resolves `@TOKEN@` placeholders to `/posts/<id>` smart links (two passes; never rewrites a resolved / edited body). |
| `OccasionSeeder`             | Seeds the calendar occasions dated relative to today (idempotent by title). |
| `ErrandSeeder`               | Seeds the sample errands: the base row + the ticket + the kind payload (delegates to the `errand/` sub-seeders), idempotent by title. |
| `QuizPoolSeeder`             | Seeds standalone quiz pools (find-or-create by title). |
| `errand/ErrandTaskSeeding`   | The SIMPLE kind's payload: the ordered `["task"]` checklist rows + the initial done flags (one `state` record). |
| `errand/ErrandHabitSeeding`  | The HABIT kind's payload: the seeded streak state (one `state` record). |
| `errand/ErrandQuizSeeding`   | The QUIZ kind's payload: find-or-create the question pool, link the errand, and an optional pre-scored submission. |

## Local rules

- **Seeding is off by default (D25).** Only `DataInitializer` is gated by
  `@SeedComponent` / `app.seed.enabled`; the seeders, the store and the stamper are
  inert components created in every environment and invoked only by the boot runner or
  by `SeedService` (the admin's per-seeder surface).
- **Idempotent, create-only.** Every seeder only creates what is missing (matched by
  title / name); existing rows — and their passwords — are never rewritten, so UI edits
  and password resets survive a restart.
- **One shared code path.** The boot seed and the admin's per-seeder run both go through
  `SeedService.run(pkg, packageDir)`; the seeders are person-first, so seeded accounts land
  in `person` directly (no mirroring).
- **Capture is a snapshot, not a link.** `SeedCaptureService` copies a live entity's
  seed shape (references resolved to **names**) plus its forward closure into the seeder
  package — the package never references the live row, so later UI edits do not
  re-seed, and removing a captured entity prunes any forward-closure member (subject /
  user / quiz) no remaining entity still references. Media is never captured. Only the
  admin's single **active** seeder (`SeedActiveService`) is the capture target.
- **The store folders are runtime state.** `app.seed.public-dir` / `app.seed.private-dir`
  (default `data/seed-packages/public` and `data/seed-packages/private`) hold the seeder
  files outside the served media space (never publicly readable); the built-in classpath
  templates are provisioned into their matching folder on first boot, and a local-only
  seeder (e.g. `family` — real accounts + password hashes, gitignored under `seed/private/`)
  may sit in the private folder.
- **Drop is content only.** The drop (via `SeedDrop`) removes the flagged product /
  assignment rows (in FK-safe order); accounts are never flagged / removed, and the
  append-only `record` rows survive as history.
- **The seeders own the rules; the packages are data only.** `resources/seed/`
  (the `public/` and `private/` folders) holds the packages — a flat `<id>.json` or a packaged `<id>/` (`package.json` + `media/`) —
  data only — the application rules live in the seeder classes. `seed/test/*.json` is
  the product-kinds test seed and is never read by the seeders.

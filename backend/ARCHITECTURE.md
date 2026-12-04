# Backend Architecture - Homework

## Overview

The backend is built with Spring Boot 3.5.16, Java 25, and PostgreSQL. It follows a standard layered architecture:
`Controller` $\rightarrow$ `Service` $\rightarrow$ `Repository` $\rightarrow$ `Entity`.

## Formatting

Java sources are formatted with **Spring Java Format** (`spring-javaformat-maven-plugin`,
declared in `pom.xml`). The `validate` goal runs on every lifecycle build
(`mvn test` / `package` / `verify`) and fails the build on any violation — run
`mvn spring-javaformat:apply` to auto-format. `mvn spring-boot:run` is a direct goal
and does not run the lifecycle, so it skips the check.

## Data Model — 5-table + product-kinds

> **Spec / ADR (source of truth for the model): `docs/DATA_MODEL.md`.** It was the
> design whiteboard for the 5-table refactor; with all nine legacy tables dropped
> (refactor plan 6.1) it is now the ADR for this model. This section is the
> backend's operational view — what the code does with the model — and
> deliberately does not copy the spec's tables and principles (that duplication
> is what drifts).

The database holds a small fixed skeleton + flexible JSONB flesh + a governed
the set of product kinds, instead of one table per type:

| Table | Role | Key points |
| --- | --- | --- |
| `person` | the actor anchor | JSONB sections (`name.login`, `password.hash`, `permissions`, `settings`, …); accounts, auth, and the typed `assignee` / `actor` edges all point at it |
| `product` | the content anchor | `kinds` (which product kinds the row is), `name`, `body`, `authors`, `subjects`, `references` (media list, links, members), `specs` (the kind's flesh, JSONB). Posts, occasions, subjects, quizzes, questions, tasks, answers, and proofs are **rows of this one table**, distinguished by `kinds` |
| `assignment` | the ticket — *what* to *whom*, by *when* | `kinds` (the obligation: `task-do` / `quiz-take` / `habit`), the typed `assignee` FK to `person(id)`, `authors` (the owner), `references` (the linked product), `specs` (`due`, recurrence, `archivedAt`) |
| `record` | append-only facts | one row per thing that happened (a quiz submission, a habit tick, a task-state change, an audit event); **never updated or deleted** — a correction is a new record; streaks and current state are *derived* from the records |
| `media` | the file anchor | ownerless — the owning product lists it in `product."references"->media` (D27); a shared file may serve several products (M2M) |

Supporting objects (created by the boot-time migrators, see
["Boot-time schema steps"](#boot-time-schema-steps-comhomeworkmigration)):
the perf objects in `public` (the `perf_product_by_subject` GIN on
`product.subjects`, the `assignment.perf_due` stored generated column +
`perf_assignment_due` b-tree), and the id sequences that replaced the dropped
tables' `IDENTITY` columns (`media_id_seq`, `person_id_seq`, `post_id_seq`,
`subject_id_seq`, `task_id_seq`, `quiz_id_seq`, `question_id_seq` — allocated by
`ProductMirror.next*Id()`). (The id bridge is gone — the legacy id *is* the product
UUID now and `ProductIds` is identity — and the `record_id_map` flush-dedupe table is
created only during a legacy `progress`/`log` → `record` copy, never kept as a bridge.)

### The product-kinds registry (com.homework.productkinds)

A **kind** is one object type as a Java type the backend enforces: a
`Kind<T>` with a stable id and a `T` spec record (its per-kind flesh). The
`ProductTypeRegistry` registry holds them; `ProductTypeRegistry.boot()` registers the current kinds (wired by
`config/ProductKindsBootstrap`, idempotent): `post`, `occasion`, `subject`, `quiz`,
`question`, `task`, `answer`, `proof`. Registering a new kind is one line — no
new table, service, or form.

- **Layered integrity (D22):** the DB holds structure only; the backend is the
  full validation layer — `SpecValidator` validates a row's `specs` against the
  kind's spec record on every write.
- **IDs as data:** relationships are ids, not JPA associations —
  `product.authors` / `product.subjects` are person/subject ids inside the
  JSONB, `references` carries media / links / members by id, and the only
  *typed* edges are the `assignment.assignee` / `record.actor` FKs to
  `person(id)`. Services materialize the legacy-shaped wire rows out of these
  ids.
- **Carrier POJOs:** the former entities (`Post`, `Errand`, `ErrandTask`,
  `Subject`, `Quiz`, `QuizQuestion`, `User`) are plain carriers the 5-table
  layers write into and read from — the wire contract (`/api/post`,
  `/api/occasion`, `/api/errand`, …) is unchanged.
- **What an errand is now:** its **ticket** (the `assignment` row) + its base
  row (the `["post"]` product that carries the description, media and
  content-search home) + its state (the `record` rows). An **occasion** is a
  plain `["occasion"]` product row (its window lives in the registry's `specs`).
- **Write path:** `ProductWrites` (product rows), `AssignmentWrites` (tickets),
  and the recorders (`SubmitRecorder`, `HabitRecorder`, `TaskStateRecorder`,
  `HabitStateRecorder`, `AuditRecordWriter`) persist the 5-table rows **in the
  caller's transaction** — a failed business write rolls back its 5-table rows
  with it.
- **Read path:** `ProductSource` (products by kind / subject / errand),
  `ErrandSource` (tickets + base rows), `RecordService` / `RecordStateReader`
  (records, incl. the derived state) — reads never create rows; the write path
  and the drop-migrator flushes share the per-row upsert SQL, so the two cannot
  drift.

> **Media:** the reference points the product→media way (D27): `Media` is
> ownerless — no JPA association — and its owning product lists it in
> `product."references"->media` (managed by `ProductMedia`). Media rows are
> always co-managed with their post (created/uploaded and deleted through
> `PostMediaService`) and read exclusively through `MediaRepository`; a file
> still referenced by another product (M2M) survives a post's deletion.

> **Post-surface scoping.** Now that plain posts, occasion bases and errand bases are
> all `product` rows, the post surface carries its own guard: `ErrandSource.isErrandBase`
> marks a base row as an errand's (so it never surfaces through the post surface), and
> deleting an errand removes its ticket, its base row and its media; deleting an
> occasion removes the base row and its `["occasion"]` product row (and its media).

### The domain read/write family

Every content domain is split the same way — a **reader** and a **writer** — so a
newcomer can predict a domain's shape from its names:

| Role            | Naming              | Owns                                                                                                                                          |
| --------------- | ------------------- | --------------------------------------------------------------------------------------------------------------------------------------------- |
| **Read**        | `*Source`           | batched, tolerant reads that restore the wire-shaped carriers from the 5-table rows (`ProductSource`, `ErrandSource`, `PostSource`, `QuizSource`, `SubjectSource`, `TaskSource`, `OccasionSource`) |
| **Write**       | `*Writes`           | validate-the-spec (D22) + persist the 5-table rows in the caller's transaction (`ProductWrites`, `AssignmentWrites`, `PersonWrites`)           |
| **SQL**         | `*Store`            | the single owner of one table's raw upsert/delete SQL, shared by the write path and the seed so the row shape cannot drift (`ProductStore` owns the `product` upserts) |
| **Read helpers**| `*Reads`            | the shared tolerant JSON/UUID/spec parsing the per-kind `*Source`s reuse (`ProductReads`)                                                     |
| **Lookup/Enrich/Deletion** | `*Lookup`, `*Enricher`, `*Deletion` | the batched name/color lookups, the multi-child response stitching, and the isolated delete cascades, per domain |

The `product` domain has the most parts because it is the one table several domains
share: `ProductSource` (the generic read), `ProductStore` (the `product` SQL),
`ProductWrites` (the domain-facing write API — spec validation + id minting + the
per-kind upsert/delete calls), `ProductReads` (the shared tolerant read helpers),
`ProductMedia` (the `references->media` section), plus the per-kind `*Source`s. The
rule is the same in every domain: **the `*Source` reads, the `*Writes` writes, the
`*Store` owns the SQL, and nothing else touches the table directly** — which is what
keeps the write path and the seed from drifting.

## API Conventions

- **Status codes**: success responses use `200` (with body) or `204` (mutations
  with no body). Missing resources are always `404` via
  `ResourceNotFoundException` — this includes `GET /api/post/{postId}/media`
  (unknown post) and `POST /api/auth/admin/reset-password` (unknown target user).
- **Error body**: every non-2xx response has the standardized shape
  `{ message, errorCode, timestamp }` produced by `GlobalExceptionHandler`;
  unexpected exceptions are logged server-side and returned as a generic 500.
  Notable codes: `STORAGE_ERROR` (500, media could not be written to storage)
  and `PAYLOAD_TOO_LARGE` (413, upload exceeds the configured max size).
- **Roles**: `ADMIN` ⊃ `EDITOR` ⊃ `READER`. Write endpoints (posts, post media,
  occasions, subjects, errands and their sub-resources, quiz pools) require
  `EDITOR`+; `READER` is strictly read-only — the errand and quiz-pool domains are
  staff-only (`READER` and guests are rejected).
- **Authentication**: JWT in `Authorization: Bearer`. The token filter rejects
  tokens for deleted, role-less, or **inactive** users — disabling an account
  immediately invalidates its existing tokens.
- **Time**: all datetimes are UTC (`Instant`, ISO-8601) on the wire; the
  frontend converts for display.
- **DTO mapping**: rows/carriers → DTOs via MapStruct (`PostMapper`,
  `SubjectMapper`, `ErrandMapper` — the mappers now map the plain carrier POJOs
  of the 5-table layers, not JPA entities); DTOs are Java records (the occasion
  response is assembled by hand in `OccasionService` — no mapper).
  `MediaResponse` is the shared media DTO used by both the post payload
  (`media`) and the post-media endpoints.
- **Partial updates**: all `PUT` endpoints accept a partial payload — a `null`
  field is left unchanged, a non-null value overwrites the current value, and a
  *blank* value for a required string field (subject name/color, post
  title/content, occasion title) is ignored so a partial update can never blank
  a required column. Consequence: nullable-reference fields (e.g. a post's
  `subjectId`) **cannot be cleared** through an update; sending `null` means
  "keep the current value". The rule is implemented once in
  `util/PartialUpdate` (`required` / `present`) and applied identically by
  `PostService`, `SubjectService`, `OccasionService` and `ErrandService`.
- **Paging**: the paged list endpoints page <em>in memory</em> (`util/Paging` over
  an in-memory list) — the content volume is small (a family + ≤1000 read-only
  classmates) and the in-memory read models already hold the full sets. The perf
  objects in `PerfSchemaMigrator` (`perf_product_by_subject`, `perf_due` +
  `perf_assignment_due`) exist so the query half (subject containment, due-date
  ranges) can move to SQL-backed paging first when the data ever outgrows this.

## Wire Surfaces — the dual contract (ADR)

The 5-table refactor is wire-compatible: **two read surfaces coexist deliberately**,
and the wire contract of the legacy one is frozen.

| Surface | Endpoints | Shape | Consumers |
| --- | --- | --- | --- |
| **Legacy carrier** (frozen) | `/api/post`, `/api/subject`, `/api/occasion`, `/api/errand*`, `/api/quiz*` | the wire-shaped carriers (`Post`, `Subject`, `OccasionRow`, `Errand`, `Quiz`, …) — the historical contract | the current frontend pages (`src/api/posts.ts`, `errands.ts`, `occasions.ts`, `subjects.ts`, `quizzes.ts`, …) |
| **Raw 5-table** | `/api/product`, `/api/assignment`, `/api/record` (all `GET`, staff-only where noted) | the raw 5-table rows (`Product` / `Assignment` / `Record` entities, `?kind=` / `?event=` / `?assignee=` filters) | the frontend's product/record read hooks; the future migration target |

Rules:

1. **The legacy surface is frozen.** No new read features land there — it is the
   stable contract the existing frontend runs on. New backend read capability goes
   to the 5-table surfaces (or the per-domain `*Source` family they share).
2. **One storage, two reads.** Both surfaces read the same `product` / `assignment`
   / `record` rows; the carrier surface materializes them into the historical wire
   shapes (tolerant, D22), the raw surface maps the entities directly. Shared logic
   (e.g. the comment-thread read) lives once in the owning domain (see
   `service/awareness/comments.CommentReads`) and is used by both surfaces.
3. **Retirement criterion.** The legacy controller/service pair for a domain can be
   deleted when every frontend consumer of its endpoints reads through the 5-table
   surfaces for that domain — at which point the carrier POJOs it uniquely owns go
   with it (the carriers shared with the wire responses stay).

## Data Flow

1. **Request**: Client sends an HTTP request with a JWT in the header.
2. **Security**: `TokenAuthenticationFilter` validates the JWT and sets the security context.
3. **Controller**: Validates input using `@Valid` and delegates to the Service layer.
4. **Service**: Orchestrates business logic, performs ID-based lookups, and maps entities to DTOs.
5. **Repository**: Performs direct database operations via Spring Data JPA.
6. **Response**: Returns a standardized `ResponseEntity` with the mapped DTO.

## Response Enrichment

Read responses are built in the service layer from the MapStruct base mapping
plus a little cross-entity data, following a two-tier rule:

- **Simple domains — map inline:** a single related value (subject name,
  author name, occasion color) is resolved next to the mapper, either with a
  `*Lookup` helper (`SubjectLookup` — now over `ProductSource.subjects()` /
  `.subjectById()`, `UserLookup`, `ErrandLookup`) or one targeted fetch
  (`OccasionService.fetchSubjectColors` batch-loads subject colors in a single
  query). No dedicated class is needed.
- **Multi-child domains — a dedicated `*Enricher`:** when a response carries a
  kind-dependent or repeated set of related rows (errands fan out to tasks,
  quiz links, or habit states), a `*Enricher` (`ErrandEnricher`) batch-loads
  them in bulk and stitches them into the response records, avoiding N+1
  queries and keeping the assembly logic in one place.

Rule of thumb: prefer MapStruct + `*Lookup` for the common case; introduce a
`*Enricher` only when more than one related collection must be resolved per
entity.

## Cross-links & the errand auto-report

Posts, errands and occasions can reference one another through markdown
"SmartLinks" — `[label](/posts/45)`, `[label](/errands/123)`,
`[label](/schedule/occasion?occasionId=4)` (the same three shapes the frontend
renders, mirrored server-side by `util/markdown/CrossLinks`). Two things build on that, and
both use **soft crosslinks**: the relationship lives *inside the markdown content*,
not in a foreign key or link table.

**`service/awareness/references/ReferenceIndex`** is the in-memory cache and single authority for the
generic SmartLinks graph. It is built **once** (lazily, on the first read, via
`ensureBuilt`) and afterwards maintained by **deltas, not rebuilds**: a change is
registered for the one item it affected and applied **after commit** — a rolled-back
write never reaches the cache, and the one-time build always lands before any delta
can. Reads and deltas are `synchronized` on the instance (negligible at this scale).
It answers the generic link questions (`referencesTo` / `referencesFrom`); the
report-specific questions (latest report per errand, report ownership, proof links)
are answered by the dedicated `service/awareness/reports/ReportIndex` read-model instead.

**`service/awareness/comments/CommentIndex`** is the in-memory index of comments: which
posts are comments (a `[Re](...)` link at the start of the content), which parent entity
(post / errand / occasion) each is attached to, and the set of comments per parent. It
follows the same protocol as its siblings: built lazily on the first read, then
maintained by after-commit deltas (see the `ContentModel` note below).

**`service/awareness/ContentModel`** is the single *write* path for all three
caches. A caller declares *what changed* — `upsertPost` / `removePost`,
`upsertErrand` / `removeErrand`, `upsertOccasion` / `removeOccasion` — and the
maintainer fans the delta out to whichever caches need it (a post touches all three, an
errand or occasion only the SmartLinks graph). It sits above the three caches and
intentionally knows nothing about their semantics, so the domain services no longer
need to know which caches exist, in what order, or that the update is deferred until
commit. Reads stay with the owning domain (report reads → `ReportIndex`, comment reads
→ `CommentIndex`, link reads → `ReferenceIndex`). The commit/rollback deferral is
shared through `util/AfterCommit` (deferred to `afterCompletion(STATUS_COMMITTED)`).

**The errand auto-report** is a plain `Post` the system generates and updates in
place whenever an errand's work changes (a SIMPLE task change, a QUIZ pass, or a
HABIT completion). There is no errand→post association: the report post's content
carries an invisible machine marker pinning it to its errand
(`ReportGrammar.MARKER_PREFIX` — an HTML comment, so it renders invisibly in markdown
but is trivially parseable) alongside a visible `[Proof](/posts/{id})` link.
The whole mechanism is co-located in the `service/awareness/reports` package: `ReportGrammar`
owns the marker and proof-link grammar (pure — no entity or Spring types — so the
index and the mapper can share it), `ReportRenderer` builds the per-kind report
bodies (SIMPLE checklist, QUIZ attempts, HABIT streak), `ReportIndex` is the
in-memory index of report pins (which posts are reports, which errand owns each, the
newest per errand, and each report's proof post), `ReportService` owns the
report lifecycle (create/refresh, the latest-report id for the detail page, feed
owner/assignee scoping, and deleting an errand's reports on errand delete), and
`QuizReportAssembler` renders the QUIZ "latest attempt" detail section. Report
lookups go to `ReportIndex` (not the generic `service/awareness/references/ReferenceIndex`, which
has no report knowledge), so no content scan runs per request. `ErrandEnricher`
batch-reads the latest-report id per errand when assembling list responses.

**Delete cascades** are isolated in per-domain helpers that reach the report
mechanism:

- deleting a **post** — `PostService.deletePost` hands the cascade to
  `PostDeletion.cascade`, which removes the post's media (rows + files), reverts the
  report-side state it implied via `ReportService.onPostDeleted` (was it a report
  → `resetHabitOnReportDeleted`, a proof → `resetHabitOnProofDeleted`, a task's proof →
  `clearTaskProofForPost`), removes the row, and clears its cache entries;
- deleting an **errand** — `ErrandDeletion.cascade` calls
  `ReportService.deleteReportsForErrand` (removing every report post pinned to
  it) and then the errand row and its cache entries.

> **Package note:** the report mechanism is co-located in `service/awareness/reports`
> (`ReportGrammar`, `ReportIndex`, `ReportRenderer`, `ReportService`,
> `QuizReportAssembler`); its callers live in `service/errand` (`ErrandDeletion`,
> `ErrandTaskService`, `ErrandQuizService`, `ErrandHabitService`, `ErrandEnricher`)
> and `service/post` (`PostService`, `PostDeletion`, `MediaIntegrityService`). All
> cache *writes* go through `service/awareness/ContentModel`, which owns the
> one-way dependency to `service/awareness/references` + `service/awareness/reports`
> + `service/awareness/comments`; the domain and cache
> packages therefore do not depend on each other cyclically. `util/AfterCommit` is
> the shared commit/rollback deferral all three caches use.

### ADR — one write path for the in-memory caches (`ContentModel`)

**Decision.** Every cache write in the app — the SmartLinks graph
(`service/awareness/references/ReferenceIndex`), the report pins
(`service/awareness/reports/ReportIndex`), and the comment index
(`service/awareness/comments/CommentIndex`) —
goes through a single `service/awareness/ContentModel`. A domain service calls it
with a plain "what changed" (`upsertPost` / `removeErrand` / `upsertOccasion` / …) and
never touches a cache directly. Reads stay in the owning domain (they know the query
semantics), so the facade is deliberately **write-only**.

**Why.** Before this, the Post / Errand / Occasion / Media services each reached into the
three caches directly — each deciding *which* caches a change touched and in *what order*,
and each re-implementing "apply only after the DB commit." That scattered the cache
topology across four packages (a new cache had to be wired into every one of them),
duplicated the commit-deferral logic, and let Post↔Report coupling leak in through the
caches. Centralizing the write path means a service states only its own fact ("this post
changed") and the maintainer owns the fan-out; `util/AfterCommit` owns the
"after commit, not after rollback" timing once, for every cache.

**Consequences.** Adding or changing a cache is a one-place change (the maintainer). The
facade sits *above* the three caches and depends on them one-way (`service/awareness` →
`service/awareness/references` + `service/awareness/reports` + `service/awareness/comments`), so the domain and cache packages never cycle. A caller
no longer needs to know a cache even exists — which is exactly the coupling that used to
leak. The `AfterCommit` hook is registered on `afterCompletion(STATUS_COMMITTED)` (not
bare `afterCommit()`): it must fire only when the transaction actually committed, which
is what the unit tests assert and what production Spring delivers.

**Rejected alternatives.** *(a)* Keep per-service cache calls — least churn, but preserves
the scattered topology and duplicated deferral that motivated this. *(b)* A Spring
application event per change — decouples the sender, but adds transactional/async-event
subtlety and makes "which caches updated" *harder* to follow, for a benefit we don't need
at this scale (~1000 readers).

## Audit Logging

The audit trail **is** the `record` table: `AuditService.log` writes one
append-only record row through `AuditRecordWriter` (the event name as
`event`, the acting person on the typed `actor` edge, `occurred` = now, the
shared note shape in `details` — the `RecordDetails` mapping), and
`AuditService.list` reads those record rows back. There is no separate
audit table — the legacy `log` table and the `AuditLog` entity went with
refactor plan 6.1 slice 8.

- **Coverage:** every content mutation is logged through `AuditService` —
  auth (`LOGIN_SUCCESS` / `LOGIN_FAILED` / `PASSWORD_RESET_BY_ADMIN`),
  users (`USER_CREATE` / `USER_UPDATE` / `USER_PASSWORD_RESET`),
  posts (`POST_CREATE` / `POST_UPDATE` / `POST_DELETE`), post media
  (`POST_MEDIA_UPLOAD` / `POST_MEDIA_ALT_UPDATE` / `POST_MEDIA_DELETE` /
  `POST_MEDIA_DELETE_ALL` / `MEDIA_FILE_PRUNE` / `MEDIA_CONTENT_PRUNE`),
  subjects (`SUBJECT_CREATE` / `SUBJECT_UPDATE` / `SUBJECT_DELETE`),
  settings (`SETTINGS_UPDATE`), occasions
  (`OCCASION_CREATE` / `OCCASION_UPDATE` / `OCCASION_DELETE`),
  errands (`ERRAND_CREATE` / `ERRAND_UPDATE` / `ERRAND_DELETE` / `ERRAND_ARCHIVE` /
  `ERRAND_UNARCHIVE` / `ERRAND_REPORT_UPDATE`) and their sub-resources
  (`ERRAND_TASK_ADD` / `ERRAND_TASK_UPDATE` / `ERRAND_TASK_DELETE`,
  `ERRAND_QUIZ_LINK` / `ERRAND_QUIZ_SUBMIT`, `ERRAND_HABIT_COMPLETE`),
  quiz pools (`POOL_CREATE` / `POOL_UPDATE` / `POOL_DELETE`,
  `POOL_QUESTION_ADD` / `POOL_QUESTION_UPDATE` / `POOL_QUESTION_DELETE`),
  seeders (`SEED_RUN` / `SEED_DROP` / `SEED_CREATE` / `SEED_COPY` / `SEED_RENAME` /
  `SEED_DELETE` / `SEED_ACTIVE` / `SEED_ADD` / `SEED_REMOVE`) — plus the media
  self-heal `MEDIA_ORPHAN_FILE_CLEANUP`.
  The `MEDIA_*_PRUNE` rules run on read paths and `MEDIA_ORPHAN_FILE_CLEANUP`
  at startup; every other entry is a write mutation. Read endpoints are not audited.
  The names live in `com.homework.service.audit.AuditAction` (the single
  code-level source of truth — `AuditAction.all()` is exactly what
  `GET /api/audit/actions` serves); services reference that class rather than raw
  strings, so a typo can never slip into a log entry.
- **Audit overloads:** `AuditService` exposes two entry points —
  `log(user, action, details)` and `log(action, details)`. **Convention: prefer
  the 2-arg form**; it resolves the acting user from the `SecurityContext`
  internally, so a service that needs the user *only* to hand to audit should
  call `log(action, details)` (subjects, occasions, pools, questions, habits,
  tasks and submissions all do). Use the 3-arg `log(user, action, details)`
  only when the record row must reference a *specific* user other than the current
  request user (a failed login has no current user; an admin password reset
  records the *target* user), or when the service needs the `User` object for
  other logic too (e.g. `PostService` re-stamps `authorId`).
- **Transaction semantics:** `AuditService.log` participates in the caller's
  transaction (it opens none of its own). A failed audit write rolls back the
  business operation with it, and a rolled-back business operation drops its
  audit entry. Deliberate trade-off: a consistent trail matters more than
  audit durability on failure at this scale.
- **Timestamp:** `record.occurred` is set by the writer at write time (an
  `Instant`); the row is never updated afterwards (append-only, P6).
- **Admin review:** `GET /api/audit` (ADMIN only, `AuditLogController`) lists
  the trail newest-first, paged, with optional filters — `action` (exact `event`
  match), `username` (case-insensitive substring of the actor, resolved through
  the typed `actor` edge to the `person` row — events with no actor never
  match) and an inclusive local-day window (`from` / `to`, `yyyy-MM-dd`) —
  filtered in `AuditService.list` over the record rows and returned as a
  `PagedResponse<AuditLogResponse>`. `GET /api/audit/actions` serves the filter
  vocabulary from `AuditAction.all()`, so the client never hard-codes the names.
  The trail is read-only — there is no delete/purge endpoint.

## Media Storage Contract

- Files are stored **flat** under `app.storage.upload-dir` (default
  `uploads/media`), each renamed to a random UUID with a whitelisted
  extension (`LocalFileStorageService.ALLOWED_EXTENSIONS`); client-supplied
  names are never used on disk.
- The URL persisted in `media.url` is the public path the app serves
  (`/uploads/media/<uuid>.<ext>`; the legacy `/uploads/images/<uuid>.<ext>` is also served). The `WebMvcConfig` static handler and the
  `SecurityConfig` permit/CORS rules use the explicit
  `app.storage.public-prefix` property (default `/uploads/**`, which must cover
  the first path segment of the upload dir), so serving and authorizing can never drift apart.
- **Delete assumes the flat layout:** `LocalFileStorageService.delete` uses
  only the last path segment of the stored URL, so stored files must live
  directly in the upload directory. Introducing subdirectories requires
  updating that method first.
- Orphan prevention: an upload writes the file first and removes it again if
  the DB save fails; deleting a post removes its media rows **and** files
  (`PostService.deletePost` → `PostMediaService.deleteAllForPost`).
- **Self-healing integrity** (three rules, each audited):
  - **Rule A (content prune)** — `MediaIntegrityService` strips markdown image
    links (see `util/markdown/MarkdownMedia`) whose URL has no surviving `media` row.
  - **Rule B (media prune)** — `MediaIntegrityService` deletes `media` rows
    whose file is gone from disk (`FileStorageService.exists`).
  - Rules A/B run in a `REQUIRES_NEW` transaction on the **read paths**
    (`PostService.getPostById` / `getAllPosts`), so inconsistencies are repaired
    the moment they are observed — without violating the read-only contract.
  - **Rule C (startup cleanup)** — `MediaIntegrityStartup` (an `ApplicationRunner`
    ordered after seeding) removes files on disk that no `media` row references
    (left by a crash between "file written" and "row saved"). Guarded by
    `app.media.cleanup-orphan-files` (default `true`).

## Occasion Color Resolution

- An occasion optionally links to a subject — the wire contract still carries
  `subjectId`, stored as the subject's id in the occasion product row's
  `subjects` list (ids as data). Create/update reject a `subjectId` that
  doesn't exist (`404`); a null `subjectId` means "no subject".
- On read, `OccasionService` resolves the response `color` to the **subject's**
  color when the occasion has a `subjectId` (the subject's color read from the
  subject product's `specs`, batched through `ProductSource`), otherwise the
  occasion's own `color` in its `specs`. The occasion's own color is still
  stored, so subject-less occasions keep their color and the frontend can keep
  sending its own color and simply read the effective one back.

## Favourites (viewer's starred items)

- **Storage:** the starred set is the `favouriteIds` list inside the viewer's
  `person` row's `settings` JSONB section — one consolidated id list for posts,
  occasions and errands, in the order starred, written by the settings endpoint
  (`SettingsService`). It is the single source of truth for favourites.
- **Read:** `FavouriteController` (`GET /api/favourites`, any authenticated
  user) → `FavouriteService` (in `service/account`) resolves those ids through
  each domain's own batched read path (`PostService.listByIds` /
  `OccasionService.listByIds` / `ErrandService.listByIds`), so plain-post
  scoping, visibility rules, media self-heal and enrichment are applied exactly
  as on the domain pages. Ids whose item was deleted or is not visible to the
  viewer are **dropped silently** (unlike the by-id endpoints' 404/403), and
  errands resolve only for staff (a READER gets an empty errand set, not an
  error).

## Boot-time schema steps (com.homework.migration)

Idempotent schema installers run as `ApplicationRunner`s, ordered
by the constants in `StartupOrder` (the single source of truth for the boot-time
ordering — distinct values, no ties):

`PersonTableMigrator` (`StartupOrder.PERSON_TABLE`) — the `person` table
(name/password/permissions/roles/contacts/settings, all JSONB) + the
`idx_person_login` unique index on `name->>'login'`; adds the `contacts` column
in place to a pre-existing table → `ProductTableMigrator`
(`StartupOrder.PRODUCT_TABLE`) — the `product` table (kinds, name, body, authors,
subjects, `"references"`, specs) — the single content anchor →
`AssignmentTableMigrator` (`StartupOrder.ASSIGNMENT_TABLE`) — the `assignment`
table (kinds, name, authors, `"references"`, the typed `assignee` FK →
`person(id)`, specs) — the ticket → `RecordTableMigrator`
(`StartupOrder.RECORD_TABLE`) — the `record` table (event, the typed `actor` FK →
`person(id)`, details, occurred) + the `idx_record_event` index — the
append-only facts → `PerfSchemaMigrator` (`StartupOrder.PERF_SCHEMA`) — the perf
objects in `public`: the `perf_product_by_subject` GIN on `product.subjects`, the
`assignment.perf_due` stored generated column (via the `perf_spec_due` immutable
function) + `perf_assignment_due` b-tree → first-boot seeding
(`seed.DataInitializer`, `StartupOrder.SEED`) → Rule C orphan-file cleanup
(`MediaIntegrityStartup`, `StartupOrder.ORPHAN_CLEANUP`).

The nine legacy tables (`user`, `subject`, `post`, `occasion`, `quiz`,
`question`, `errand`, `progress`, `log`, plus `task`) are no longer part of the
model — the completed 5-table refactor (refactor plan 6.1) re-pointed every read
and write onto the five tables, and the drop-migrators that carried legacy
databases forward were removed once the legacy schema was gone. These installers
therefore only *create* the 5-table model (and its perf objects); they are
idempotent and no-ops on a current database.

Every step guards on the old shape's presence via `SchemaInspector`
(`tableExists` / `columnExists`), so it is a no-op on a fresh or already-migrated
database. They live in `migration/`, not in `service/`, because they are boot-time
infrastructure, not business services.

The steps are gated by `app.migration.enabled` (default `true`) — independent of the
first-boot seeding flag `app.seed.enabled`, so disabling seeding never skips schema
migrations.

## Authentication Details

- `TokenAuthenticationFilter` performs a **DB lookup on every request** — it
  loads the **`person` row** (via `PersonRepository`) and materializes the
  in-memory `User` shape through `PersonUserMapper`, so the granted authority
  (`ROLE_…`), the `active` gate, and `SubjectAccess`'s parent flag all come
  from `person.permissions`. Deliberate trade-off: disabling an account
  immediately invalidates already-issued tokens (no revocation list needed) at
  the cost of one indexed `SELECT` per authenticated request. Do not cache this
  lookup without adding invalidation.
- Requests without a valid token remain anonymous; endpoints that require
  authentication reject them with a 401 from the filter chain entry point.
- `CurrentUser.current()` is the single supported way for service code to
  obtain the authenticated user — the filter stores the materialized `User`
  carrier as the authentication "details", and services capture it once per
  write method.

## Service Interactions (cross-service call graph)

A few services deliberately reach past their own repository. These are the
only non-obvious cross-service links, and they are all one-directional (no
circular dependencies):

- `PostService → PostMediaService` — deleting a post also deletes its media
  rows **and** their files on disk via `PostMediaService.deleteAllForPost`, so
  post deletion never leaves orphans. `PostService` therefore depends on
  `PostMediaService`, not the other way round.
- `PostService → MediaIntegrityService` and
  `PostMediaService → MediaIntegrityService` — the read paths
  (`PostService.getAllPosts` / `getPostsBySubject` / `getPostById`, and
  `PostMediaService.getMediaForPost`) trigger the Rule A/B self-heal before
  returning data.
- `seed.DataInitializer` and `service.MediaIntegrityStartup` are both
  `ApplicationRunner`s. Their relative order is enforced with `@Order` using the
  `StartupOrder` constants (the single source of truth for the boot-time ordering —
  see "Boot-time schema steps"): the seeders run at `StartupOrder.SEED` and the
  Rule C orphan-file cleanup at `StartupOrder.ORPHAN_CLEANUP`, so any media the
  seed data creates already exists when the cleanup computes its "referenced" set
  and cannot be mistaken for an orphan. (`DataInitializer` runs every seeder in the
  packages store through `seed.SeedService.run(pkg, packageDir)`, and the same path is
  reachable at runtime as `POST /api/seed/packages/{id}/run` via
  `controller.SeedController` (ADMIN); `SeedService.drop(id)` removes the content
  the `SeedFlagStamper` claimed under that seeder's `specs.seed` flag.)
- **Cross-domain readers compose, not bypass** — `SearchService` and
  `FavouriteService` (both read-only) build their results out of the owning domain's
  services (`PostService`, `OccasionService`, `ErrandService`) rather than reaching
  into repositories. Favourites in particular resolve each starred id through the
  batched by-id read paths (`PostService.listByIds` / `OccasionService.listByIds` /
  `ErrandService.listByIds`), which run the exact domain pipeline (plain-post
  scoping, visibility, media self-heal, enrichment) and differ only in dropping
  missing/invisible ids instead of 404/403. The only cross-domain role check they
  share is `CurrentUser.isStaff()` (errands are staff-only content).
- **Report / cross-link coupling** — `PostService` (post) reaches the report domain
  on delete (`ReportService.isReportPost` / `reportErrandOf` /
  `resetHabitOnReportDeleted` / `resetHabitOnProofDeleted` /
  `clearTaskProofForPost`), and errand delete cascades through `ErrandDeletion` →
  `ReportService.deleteReportsForErrand`. `OccasionService` reads the generic
  "who links to whom" graph through `service/awareness/references/ReferenceIndex`;
  `MediaIntegrityService` refreshes both `ReferenceIndex` and
  `service/awareness/reports/ReportIndex` when it prunes post content. See "Cross-links & the
  errand auto-report".

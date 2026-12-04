# Homework — Backend

Spring Boot 3 (Java 25, Maven) REST API. Serves the React frontend and owns
all business logic, persistence (PostgreSQL), JWT auth, and file storage.

## Quick start (dev)

```bash
mvn spring-boot:run        # API on :3001 (expects PostgreSQL at localhost:5432/appdb)
mvn test                   # unit tests (no DB required)
```

Swagger UI: <http://localhost:3001/swagger-ui/index.html> (public).

Configuration lives in `src/main/resources/application.properties`; the
schema is created from `src/main/resources/schema.sql` (`ddl-auto=none`).
Key settings:

| Property | Notes |
| --- | --- |
| `JWT_SECRET` (env) | **must** be set in production; min 32 bytes (dev fallback in properties) |
| `app.seed.enabled` | first-boot seeding toggle (default `false` — D25; `start.sh` opts in for dev; idempotent while on — it runs every seeder in the store). Per-seeder runtime run/drop is separate: the admin seeder API (`/api/seed/packages`) works in any environment |
| `app.storage.upload-dir` | where media is stored and served from (default `uploads/media`; legacy `uploads/images` also served) |
| `app.cors.allowed-origins` | CORS allow-list, read by `SecurityConfig` |

## Package layout

```
com.homework
├── config/        SecurityConfig, WebMvcConfig (upload static handler), Jackson config
├── controller/    REST endpoints (thin; validation + HTTP concerns only)
├── dto/           Request/response records (no JPA entities leak through)
├── entity/        JPA entities + enums (User, Post, Subject, Occasion, Media, AuditLog,
│                  Errand/ErrandTask/ErrandQuiz/Progress, QuizPool/QuizQuestion,
│                  Role/ErrandKind/QuizQuestionType)
├── exception/     BusinessException hierarchy + GlobalExceptionHandler (@ControllerAdvice)
├── mapper/        MapStruct mappers (entity ↔ DTO)
├── repository/    Spring Data JPA repositories
├── seed/          Seeding (DataInitializer boot runner + SeedService per-seeder run/drop
│                  + SeedPackagesStore + per-domain seeders + SeedFlagStamper)
├── security/      JwtService, TokenAuthenticationFilter, CurrentUser, RolePolicy, SubjectAccess
├── service/       Business logic, grouped by domain
│   ├── account/   AuthService, UserService, SettingsService
│   ├── audit/     AuditService, AuditAction
│   ├── errand/    ErrandService + task/quiz/habit kind-services, ErrandLookup, ErrandEnricher,
│   │              ErrandDeletion
│   ├── awareness/ Report engine + smartlinks (see ADR 0001)
│   │   ├── ContentModel   single delta-cache write path
│   │   ├── references/    ReferenceIndex (in-memory smartlinks graph)
│   │   └── reports/       ReportService, ReportGrammar, ReportIndex, ReportRenderer, QuizReportAssembler
│   ├── occasion/  OccasionService
│   ├── post/      PostService, PostMediaService, MediaIntegrityService, MediaIntegrityStartup
│   ├── quiz/      PoolService, QuestionService, ScoringService (ChoiceScorer, TextScorer, QuestionScorer, Aggregator), QuestionOptions, QuizPoolLookup
│   ├── subject/   SubjectService, SubjectLookup
│   └── storage/   FileStorageService + LocalFileStorageService
└── util/          Pure helpers (Json, CrossLinks, Maps, MarkdownMedia, PartialUpdate, PostContentAnalyzer, InstantDeserializer)
```

## Conventions

- **Errors:** services throw `BusinessException` subtypes
  (`ResourceNotFoundException` → 404, `BadRequestException` → 400, …);
  `GlobalExceptionHandler` maps them plus validation/authorization failures
  and Spring request failures (bad path variable → 400, missing parameter
  → 400, wrong method → 405, wrong Content-Type → 415) to the standard
  `ErrorResponse` body. No controller catches exceptions.
- **Layering:** controllers are thin passthroughs (return DTOs / 204 via
  `@ResponseStatus`); entity→DTO mapping, ownership checks and existence
  checks live in services, so `getXById` methods throw 404 directly.
- **Authz:** path-level rules in `SecurityConfig` (only `/api/auth/login`,
  `/uploads/**`, and swagger are public); endpoint-level roles via
  `@PreAuthorize` using the shared SpEL constants in `security/RolePolicy`
  (write endpoints require `EDITOR`+, `READER` is read-only).
- **Post deletion:** `PostService.deletePost` removes the post's media rows
  **and** their files on disk via `PostMediaService.deleteAllForPost`, so no
  orphaned files accumulate.
- **Media self-healing:** inconsistencies are repaired automatically — Rules A/B
  (`MediaIntegrityService`) prune dangling image links and missing-file media
  rows on read paths, and Rule C (`MediaIntegrityStartup`) removes orphan files
  at startup. See `ARCHITECTURE.md` ("Media Storage Contract").
- **Audit:** every content mutation and auth event is recorded via
  `AuditService`; the action names and the transaction semantics are
  documented in `ARCHITECTURE.md` ("Audit Logging").
- **Storage:** uploads go to `app.storage.upload-dir` (default `uploads/media`; the legacy `uploads/images` location is also served),
  stored under a random UUID name with a whitelisted extension, served
  through the static resource handler.
- **Seed data:** `seed/` package; the seeders are self-contained JSON packages in
  `src/main/resources/seed/packages/*.json` (plus `seed/test/all-kinds.json`, the
  product-kinds test seed — never read by the seeders). **Boot seeding is off by
  default** (D25) — `app.seed.enabled=true` opts in (`start.sh` does for dev) and runs
  every seeder in the store through `SeedService.run(pkg, packageDir)`. The gate
  (`@SeedComponent`) guards only the `DataInitializer` boot runner: the seeders, the
  store and `SeedFlagStamper` are inert components shared with the admin's per-seeder
  surface. `SeedService` runs one seeder at runtime (`POST /api/seed/packages/{id}/run`)
  or drops its content by the `specs.seed` flag the `SeedFlagStamper` claims
  (`POST /api/seed/packages/{id}/drop`) — ADMIN-only (`SeedController`), idempotent,
  accounts never touched.

## Tests

```bash
mvn test
```

Coverage spans every domain and is almost entirely pure unit tests (no Spring
context or database required):

- **Posts & media:** `PostServiceTest`, `PostMediaServiceTest`, `PostControllerTest`,
  `PostContentAnalyzerTest`, `MarkdownMediaTest`, `MediaIntegrityServiceTest`,
  `MediaIntegrityStartupTest`
- **Subjects:** `SubjectServiceTest`, `SubjectAccessTest`
- **Occasions:** `OccasionServiceTest`
- **Errands:** `ErrandServiceTest`, `ErrandControllerTest`
- **Quiz & scoring:** `PoolServiceTest`, `QuestionServiceTest`, `ChoiceScorerTest`, `TextScorerTest`,
  `ScoringServiceTest`
- **Auth & security:** `AuthServiceTest`, `JwtServiceTest`,
  `TokenAuthenticationFilterTest`
- **Settings & storage:** `SettingsServiceTest`, `LocalFileStorageServiceTest`
- **Cross-cutting:** `GlobalExceptionHandlerTest`, `InstantDeserializerTest`
- **Seeding:** `UserSeederTest`, `SubjectSeederTest`, `PostSeederTest`,
  `OccasionSeederTest`, `ErrandSeederTest`, `DataInitializerTest`, `SeedServiceTest`,
  `SeedControllerTest` (the admin seeder surface)

`ApiSmokeTest` is the one DB-backed (full-stack) test and is **opt-in**, so
`mvn test` stays green without infrastructure. Run it against a local database with:

```bash
mvn test -Dbackend.integration=true
```

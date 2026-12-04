# `service` — the domain services index

The business logic, grouped by domain. Every content domain follows the same
`*Source` (read) / `*Writes` (write) / `*Store` (SQL) family pattern, and the cross-service
links are deliberately one-directional (no circular dependencies). This file is the
navigation entry point — each domain's own README lists its files and local rules, and
`backend/ARCHITECTURE.md` is the single source of truth for the cross-cutting design.

> The data model, the API conventions, the media self-heal, the audit logging, the
> awareness / report ADRs and the cross-service call graph are all owned by
> [`../../ARCHITECTURE.md`](../../../../../../ARCHITECTURE.md).

## Domain packages

| Package             | Domain | Own README |
| ------------------- | ------ | ---------- |
| `service/product`   | The `product`-table read / write family — the content anchor (posts, occasions, subjects, quizzes, questions, tasks, …). | [product/](product/README.md) |
| `service/record`    | The append-only `record` model — the recorders and the state reads (streaks, checklist state, submissions). | [record/](record/README.md) |
| `service/errand`    | Errands (SIMPLE / QUIZ / HABIT) — the practice half of the study loop. | [errand/](errand/README.md) |
| `service/awareness` | The in-memory content caches — SmartLinks graph, the errand auto-report index, the comment index. | [awareness/](awareness/README.md) |
| `service/account`   | Accounts, auth, personal settings, favourites, user management. | — |
| `service/assignment`| The errand ticket (`assignment` row) read / write + the plain-post scoping guard. | — |
| `service/post`      | Posts, media upload / integrity (Rules A/B/C), enrichment, delete cascade. | — |
| `service/quiz`      | The question-bank CRUD and the per-type scoring (choice / text / order / match / sort). | — |
| `service/subject`   | Subjects (CRUD, name search, parent / kid visibility). | — |
| `service/occasion`  | Calendar occasions (window validation, color resolution). | — |
| `service/audit`     | The audit trail (`AuditService` + the `AuditAction` vocabulary). | — |
| `service/search`    | Cross-domain read-only search (posts, occasions, errands). | — |
| `service/storage`   | File storage (the `FileStorageService` contract + the local impl). | — |

## Related packages (outside `service/`)

| Package          | Role |
| ---------------- | ---- |
| `productkinds`   | The product-kinds registry — `Kind<T>`, the spec records, the validator (the D22 type-safety net). See [`productkinds/README.md`](../productkinds/README.md). |
| `carrier`        | The wire-shaped carrier POJOs — the middle layer between the 5-table rows and the DTOs. See [`carrier/README.md`](../carrier/README.md). |
| `seed`           | First-boot seeding + the admin seed / drop. See [`seed/README.md`](../seed/README.md). |
| `mapper`         | The MapStruct carrier → DTO mappers (`PostMapper`, `SubjectMapper`, `ErrandMapper`). |
| `dto`            | The request / response records, grouped by domain. |
| `entity`         | The 5-table JPA entities (`Person`, `Product`, `Assignment`, `Record`, `Media`). |
| `repository`     | The Spring Data repositories for the 5-table entities. |
| `migration`      | The boot-time schema installers (ordered by `StartupOrder`). |
| `security`       | `JwtService`, `TokenAuthenticationFilter`, `CurrentUser`, `RolePolicy`, `SubjectAccess`, `ErrandSeal`. |
| `exception`      | The `BusinessException` hierarchy + `GlobalExceptionHandler`. |
| `util`           | Framework helpers (`Paging`, `PartialUpdate`, `Json`, `AfterCommit`, …) + the `markdown/` cross-link utilities. |
| `config`         | The Spring wiring (`SecurityConfig`, `JacksonConfig`, the `@ConfigurationProperties`, `ProductKindsBootstrap`). |

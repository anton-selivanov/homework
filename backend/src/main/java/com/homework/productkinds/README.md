# `productkinds` — the product-kinds registry

A **kind** is one object type as a Java type the backend enforces: a `Kind<T>` with a
stable id and a `T` spec record (its per-kind flesh). The `ProductTypeRegistry` holds
them and `SpecValidator` validates a row's `specs` against the kind's contract on every
write (D22 — "the backend is the full validation"). Registering a new kind is one line —
no new table, service, or form.

> The full design — the data model, the kind semantics, the validation rules — is owned
> by [`../../ARCHITECTURE.md`](../../../../../../ARCHITECTURE.md) (spec / ADR:
> `docs/DATA_MODEL.md`). This README only lists the package and its local rules.

## Layout

| File                    | Role |
| ----------------------- | ---- |
| `Kind<T>`               | The interface every kind implements: `id()`, `specs()` (the governed spec record), `members()` (allowed member kinds), `references()` (allowed thing-edges), `workflow()`, `perms()`. |
| `ProductTypeRegistry`   | The `KINDS` registry: `boot()` registers the current kinds (idempotent), plus `byId` / `isRegistered` / `all` / `register` / `clearForTests`. Lookups are by stable kind id. |
| `SpecValidator`         | Validates a row's `specs` JSONB against the kind's declared spec type — required own keys (D17), round-trip through the declared type (drift guard), unknown keys tolerated (D23). |
| `SpecRequired`          | Annotation marking a specs record component as *required by its kind* (per-kind requiredness, D17). |
| `Specs`                 | The record ⇄ JSONB mapping for specs: one `write` / `read` pair used wherever a spec record is stored. |
| `MemberSpec`            | The allowed member kinds for a composed kind (e.g. a quiz is composed of `question` members); `none()` for atomic kinds. |
| `Refs`                  | The allowed thing-edges on an object's `references`: `media` / `links` (D9). |
| `Workflow`              | A reusable state workflow: ordered states + legal transitions (`canTransition`). |
| `Workflows`             | Shared workflows (the `publish` lifecycle) — kinds reference these instead of re-declaring (D32). |
| `Permissions`           | A shared permission matrix: minimum role per action (`allows(role, action)`). |
| `Perms`                 | Shared permission matrices (the `editorWritesReaderResponds` content matrix, D32). |
| `PostKind` / `PostSpec`         | The `post` kind + its governed spec. |
| `OccasionKind` / `OccasionSpec` | The `occasion` kind + its spec (`start` is the one required field, D17). |
| `SubjectKind` / `SubjectSpec`   | The `subject` kind + its spec (color / order / parent). |
| `QuizKind` / `QuizSpec`         | The `quiz` kind + its spec (composition is its members). |
| `QuestionKind` / `QuestionSpec` | The `question` kind + its spec (type / options / scorer). |
| `TaskKind` / `TaskSpec`         | The `task` kind + its spec (weight / order). |
| `AnswerKind` / `AnswerSpec`     | The `answer` kind + its spec (the submitted value). |
| `ProofKind` / `ProofSpec`       | The `proof` kind + its spec (habit evidence). |

## Local rules

- **One kind = one `Kind<T>` + one spec record + one line in the registry.** The blast
  radius of a kind is limited by design — the JVM owns the shape, the backend validates
  against it, and a change is a rebuild (no DSL, no runtime plugin loading).
- **The backend is the validation layer (D22).** `SpecValidator` runs on every write
  (`ProductWrites` / the recorders call it); a violation is a 400, not a 500.
- **Specs are plain Java records** serialized to the `specs` JSONB via `Specs`; the
  record is the schema (principle 3).
- **Share, don't re-derive (D32).** Workflows and permission matrices come from
  `Workflows` / `Perms`; a kind references a shared one instead of declaring its own.
- **The governance sections are reserved, not enforced (D32/D35).** The
  `members` / `references` / `workflow` / `perms` sections of `Kind` are the ADR's
  registry design (`docs/DATA_MODEL.md`) and stay uniform across kinds, but nothing in
  production enforces them at runtime — the round-trip test is their only consumer. A new
  kind copies the shared declarations (`MemberSpec.none()`, `Refs.…`,
  `Workflows.publish()`, `Perms.editorWritesReaderResponds()`); if the design changes,
  change the ADR first.
- **Unknown `specs` keys are tolerated (D23)** — free-form pockets pass through untouched;
  the `specs.seed` flag (step 5.1/5.2) relies on this.

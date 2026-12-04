# `service/errand` — the errand domain (SIMPLE / QUIZ / HABIT)

Errands are the *practice* half of the study loop: a SIMPLE checklist, a QUIZ drawn from
a reusable pool, or a HABIT with a streak. An errand is **ticket-primary** (refactor
plan 6.1 slice 14): its ticket (kind, assignee, QUIZ link, due, recurrence) lives in
the `assignment` row, its base row (title / content / author / subject / timestamps)
in the shared `post` row, and its state (checklist, habit ticks, quiz submissions,
archive) in the append-only `record` model. `Errand` is the legacy-shaped carrier
POJO the layers materialize and write with — no table of its own (the legacy
`errand` subtype table went with the drop).

> The full design — the data model, the report mechanism, the delete cascades — is
> owned by [`../../ARCHITECTURE.md`](../../../../../../../ARCHITECTURE.md). This README only lists the
> package and its local rules.

## Layout

| File | Role |
| --- | --- |
| `ErrandService` | Core CRUD: the shared list pipeline (`filteredResponses` — the 4-arg un-paged variant serves cross-domain readers such as search; the 8-arg variant is the client's infinite-scroll contract), create, partial update, archive/unarchive, and delete. |
| `ErrandLookup` | Shared lookups for every errand service: `require` (404), `requireKind`, parent/kid visibility (assert + filter). |
| `ErrandEnricher` | Entity → `ErrandResponse` with batched reads (tasks, habit state, quiz submissions) — no per-errand N+1. |
| `ErrandDeletion` | The explicit delete cascade: every child row removed before the parent (plain id FKs, no JPA associations), including the errand's report post. |
| `ErrandTaskService` | SIMPLE kind: the ordered checklist — add (SIMPLE only), toggle, delete, proof posts. |
| `ErrandHabitService` | HABIT kind: idempotent daily completions, streak growth/reset. |
| `ErrandQuizService` | QUIZ kind: link a pool (same subject enforced), take sanitized questions (the answer key is never exposed; presentation order shuffled away from the stored key), submit + score, attempt history. |
| `TaskProgress` | The single source of truth for an errand's progress value and the SIMPLE task-progress math (weights). |
| `TaskState` | One entry of a SIMPLE errand's per-task state (done flag + proof id), carried in the `state` record's `answers`. |

The 5-table halves live in the shared packages: `ErrandSource` / `AssignmentWrites`
(`service/assignment`) own the ticket read/write + the plain-post scoping guard
(`isErrandBase`), `ProductSource` / `ProductWrites` (`service/product`) the `post`
base product + the `["task"]` checklist rows, and the recorders
(`service/record` — `TaskStateRecorder`, `HabitRecorder`, `HabitStateRecorder`,
`SubmitRecorder`) the append-only state.

## Local rules

- **State is the record model.** Checklist state, habit ticks, quiz submissions and the
  archive stamp are append-only `record` rows (+ the ticket's `specs.archivedAt`);
  corrections and re-takes are <em>new</em> records, never updates. Never reintroduce a
  per-kind state table.
- **Staff-only domain.** The controllers reject `READER` and guests entirely; the
  cross-domain readers (search, favourites) drop errands for non-staff callers instead
  of erroring.
- **List reads share one pipeline.** Both `list` variants go through
  `filteredResponses`; keep the fetch → filter → visibility → enrich sequence in that
  one place.
- **Kind checks at the edge.** Each kind service asserts the errand's kind via
  `ErrandLookup.requireKind` before touching kind-specific state.
- **Reports are owned by `awareness/reports`** — this package only reacts to them
  (e.g. deleting the report post on errand delete); report creation/refresh is the
  reports' job.
- **Quiz scoring lives in `service/quiz/ScoringService`** — the errand side links the
  pool and records attempts; the question-bank CRUD and scoring stay in the quiz
  domain.

# `service/record` — the append-only `record` model

The `record` table holds the append-only facts (P6): a quiz submission, a habit tick, a
task-state change, an audit event. Records are **never updated or deleted** — a
correction is a new record — and the current state (streaks, checklist done / proof,
archive) is *derived* from the records. This package owns both sides: the write-time
recorders and the state reads.

> The full design — the data model, the state-derivation rules, the audit trail — is
> owned by [`../../ARCHITECTURE.md`](../../../../../../../ARCHITECTURE.md). This README
> only lists the package and its local rules.

## Layout

| File               | Role |
| ------------------ | ---- |
| `RecordService`    | The `/api/record` read API: a paged list (event / actor / assignment filters) and a get-by-id over the JPA `Record` entity. Reads only. |
| `RecordStateReader`| The state reads derived from the `record` rows: the SIMPLE checklist state (`taskStateArray`), the HABIT streak state (`habitStates`), the QUIZ submission history (`submissions`), the archive stamp (`archivedAt`), and the proof-reference lookup (`errandsReferencingProof`). |
| `TaskStateRecorder`| The SIMPLE checklist's write-time recorder: re-records the checklist's current `TaskState` array as one append-only `state` record. |
| `HabitRecorder`    | The habit-tick writer: one `proof` product (the evidence) + one append-only `completion` record (the streak, derived from records). |
| `HabitStateRecorder`| The HABIT state's write-time recorder: the seeded initial streak (`state` record) and the "done today" reset (`reset` record — deliberately its own event). |
| `SubmitRecorder`   | The quiz-take writer: one `answer` product per answered question + one append-only `submission` record (score / total / per-question answers). |
| `AuditRecordWriter`| The audit trail's writer: every audit event a write service records becomes one append-only `record` row. |
| `RecordDetails`    | The shared `details` shape for the recorders (the `note` wrapping) so the write and read sides agree. |
| `RecordStore`      | The single owner of the `record` row SQL — every recorder inserts through this one statement (the `*Store` rule the other 5-tables apply). |
| `RecordEvents`     | The single code-level event vocabulary (`state` / `reset` / `completion` / `submission`) the recorders emit and `RecordStateReader` filters on, so a writer and a reader can never drift apart. |

## Local rules

- **Append-only (P6).** Records are never updated or deleted — a correction or a re-take
  is a *new* record. Never add an update / delete path to `record`.
- **One SQL owner.** Every `record` insert goes through `RecordStore.insert` — do not add
  a raw `INSERT INTO record` in a recorder (the same rule the other tables' `*Store` apply).
- **One event vocabulary.** Record events are named via `RecordEvents` (the writers) and
  matched against `RecordEvents` (the readers) — never a bare string literal, so the write
  and read sides cannot drift (the same rule `AuditAction` applies to its audit events).
- **State is derived, not stored.** Streaks, the checklist's done / proof state, and the
  archive stamp are all read from the records (`RecordStateReader`) — there is no mutable
  state counter. The streak is the consecutive-day run of tick days, not a field.
- **The record IS the audit trail.** `AuditService.log` writes through
  `AuditRecordWriter`; `AuditService.list` reads those same rows back. There is no
  separate audit table.
- **Write in the caller's transaction.** Every recorder runs inside the business
  operation's transaction, so the record commits or rolls back with it.
- **Tolerant reads.** A missing / malformed `details` degrades to an empty fact — it never
  fails the read (D22).

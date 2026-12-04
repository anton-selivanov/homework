# `service/assignment` — the `assignment` (ticket) table

An errand is a **ticket**: the `assignment` row carries the ticket fields (kind, assignee,
the QUIZ link, due / recurrence), while its shared `post` base row (same id) carries the
content, media home and content-search home. This package owns the ticket's reads and
writes over that split.

> The full design — the 5-table model, the `references.base` link, the ticket state — is
> owned by [`../../ARCHITECTURE.md`](../../../../../../../ARCHITECTURE.md) and
> `docs/DATA_MODEL.md` §4.3. This README only lists the package and its local rules.

## Layout

| File                 | Role |
| -------------------- | ---- |
| `AssignmentIds`      | Lookups over the ticket's native `references.base` link — base product id ⇄ assignment id (single + batch). The stable bridge between the wire's base id and the 5-table `assignment` id. |
| `AssignmentService`  | The `/api/assignment` read API: a paged list (kind / assignee filters) and a get-by-id over the JPA `Assignment` entity, stamping the `legacyId` for the frontend. Reads only. |
| `AssignmentWrites`   | The errand write path: the single owner of the `errand`→`assignment` row shape, the single-row upsert and the delete (archive stamp as an explicit intent). |
| `ErrandSource`       | The errand read source: materializes the wire-shaped `Errand` carriers from the ticket + its `post` base row, for the errand services and enrichers. |

## Local rules

- **The ticket is the `assignment` row; the content is the base row.** The two share one
  id (the wire's base id). Do not duplicate the base-row content into the ticket — the
  `references.base` link is the only bridge.
- **One owner of the ticket row shape.** All ticket upserts/deletes go through
  `AssignmentWrites`; the read side (`ErrandSource` / `AssignmentService`) never writes.
- **Write in the caller's transaction.** `AssignmentWrites` runs in the business
  operation's transaction, so an errand write and its ticket commit or roll back together.
- **State lives in `record`.** The archive stamp is the ticket's own `specs.archivedAt`;
  the checklist / habit / quiz *state* is the record model — see `service/record`.
- **The `references.base` bridge is the id contract.** `AssignmentIds` is the single home
  for base ⇄ assignment lookups (no other class re-derives it).

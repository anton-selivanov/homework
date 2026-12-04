# `carrier` — the wire-shaped carrier POJOs

After the 5-table refactor the former JPA entities are **plain carrier POJOs**: the
layers materialize them from the 5-table rows and write with them, but they have no table
of their own. They keep the long-standing **wire shape** (`/api/post`, `/api/occasion`,
`/api/errand`, …) so the enrichment pipelines, the MapStruct mappers, and the client
contract are all unchanged. This package is the middle layer of the chain:

```
5-table rows (product / assignment / record)  ⇄  carrier (this package)  ⇄  DTO (wire)
```

> The full design — the data model, the "ID-based relationship pattern", the mappers — is
> owned by [`../../ARCHITECTURE.md`](../../../../../../ARCHITECTURE.md). This README only
> lists the package and its local rules.

## Layout

| File               | Role |
| ------------------ | ---- |
| `ContentBase`      | A content base row: `title`, markdown `content`, `authorId`, `subjectId`, timestamps. Every content item is a base row sharing this id space — the generic base-row carrier. |
| `Post`             | A plain post — a `ContentBase` with no ticket. The plain-post surfaces (`PostService` / `PostMapper` / the post seeders) work in terms of this type. |
| `Errand`           | Extends `Post` with the ticket fields: `kind`, `assigneeId`, the QUIZ link (`quizId` + `quizShuffle`), `dueAt`, recurrence. An errand's id IS its base row's id. |
| `ErrandTask`       | A SIMPLE errand's checklist item: `errandId`, `orderNumber`, `text`, `weight`. (The done / proof state is the record model's `TaskState`, not this row.) |
| `OccasionRow`      | One occasion as a plain content row — `title` / `content` / `authorId` / `subjectId` / timestamps plus the window / color / location the product's `OccasionSpec` carries. The carrier the occasion read source (`ProductSource`) and write path (`ProductWrites`) share. |
| `Subject`          | A study subject: `name`, `description`, `color`, `orderNumber`, `parent`. |
| `Quiz`             | A named, reusable question bank scoped to a subject: `title`, `subjectId`. |
| `QuizQuestion`     | A question in a bank: `prompt`, `type`, `options` (scored items, JSON), `scorerStrategy`. |
| `User`             | An account: the `person` row's login / role / nickname / active / parent, as a carrier. |
| `Role`             | The role enum (`READER` / `EDITOR` / `ADMIN`) + `isStaff()` (EDITOR or ADMIN). |
| `ErrandKind`       | The errand kind enum (`SIMPLE` / `QUIZ` / `HABIT`). |
| `QuizQuestionType` | The question type enum (`TEXT` / `CHOICE` / `ORDER` / `MATCH` / `SORT`) — selects the scoring rule. |
| `ScorerStrategy`   | How matched items combine into a 0.0–1.0 score (`PARTIAL_CREDIT` / `BEST_PICK` / `ALL_OR_NOTHING`). |

## Local rules

- **Carriers are not entities.** None of these is a JPA entity — the row lives in the
  5-table model (`product` / `assignment` / `record`) and the carrier is the read / write
  shape the services, enrichers, seeders and mappers run on. Do not add `@Entity`.
- **They preserve the wire shape.** The field names and types are the client contract —
  changing one changes the API. The product UUID IS the content id (a post's id, an
  errand's id, a question's id are all the same UUID).
- **`Errand extends Post extends ContentBase`** on purpose: an errand is a ticket over a
  base row, so it carries the base-row fields plus the ticket fields. Keep the
  ticket-specific fields on `Errand`, the base-row fields on `ContentBase` (a plain post
  is a `ContentBase` with no ticket).
- **Enums are stored by name.** `Role`, `ErrandKind`, `QuizQuestionType` and
  `ScorerStrategy` are persisted as their enum name (`VARCHAR`) and exposed to the client
  as the same uppercase string.
- **State lives elsewhere.** A carrier carries the *structure*; the mutable *state*
  (checklist done / proof, habit streak, quiz submissions) is the `record` model — see
  `service/record`.

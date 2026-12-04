# `service/product` — the `product`-table read/write family

The `product` table is the 5-table model's content anchor: posts, occasions, subjects,
quizzes, questions, tasks, answers and proofs are all rows of this one table,
distinguished by their `kinds` (see `docs/DATA_MODEL.md`). This package owns how those
rows are read into the wire-shaped carriers and written back — the
`*Source` / `*Writes` / `*Store` family.

> The full design — the data model, the product-kinds registry, the media edge — is
> owned by [`../../ARCHITECTURE.md`](../../../../../../../ARCHITECTURE.md). This README
> only lists the package and its local rules.

## Layout

| File              | Role |
| ----------------- | ---- |
| `ProductSource`   | The thin read façade: the long-standing single read entry point the rest of the code depends on. Delegates to the per-kind readers below. |
| `PostSource`      | Reads the post surface — plain posts, the un-scoped content base rows, the `errandBaseIds` plain-post guard, and the raw batched id-fetch (`rawByIds`, unmaterialized 5-table rows) — from the `product` table. |
| `OccasionSource`  | Reads occasions (kinds `["occasion"]`) into `OccasionRow` carriers (window / color / location from the registry specs). |
| `SubjectSource`   | Reads subjects (kinds `["subject"]`) into carriers, plus the per-subject post counts. |
| `QuizSource`      | Reads quiz banks (kinds `["quiz"]`) and their questions (kinds `["question"]`, the quiz's `references.members`). |
| `TaskSource`      | Reads the SIMPLE checklist's `["task"]` rows (linked to their owning errand base) into `ErrandTask` carriers. |
| `ProductReads`    | The shared tolerant JSON / UUID / spec helpers every reader reuses (`kindJson`, `subjectProductJson`, `readSpecs`, `uuidOf`, `containsText`, `inClause`, …). |
| `ProductWrites`   | The domain-facing write API: spec validation (D22) + id minting + the per-kind upsert / delete calls into the store. |
| `ProductStore`    | The single owner of the `product` row SQL — every upsert funnels through one shared `upsert(ProductRow)`; also the delete sweep and the upsert payload records (`ProductRow`, `SubjectUpsert`, `QuestionUpsert`, `QuizUpsert`, `TaskUpsert`). |
| `ProductMedia`    | The product→media edge (`product."references"->media`, D27): add / remove / read a product's media ids, plus the M2M `referencedElsewhere` guard. |
| `ProductService`  | The `/api/product` read surface over the JPA `Product` entity: a kinds-filtered list, get-by-id, get-by-kind-and-id, and the comment-section read (through the shared `awareness/comments.CommentReads` core). |

## Local rules

- **One SQL owner.** `ProductStore` owns the `product` upsert / delete SQL; every write
  funnels through its single shared `upsert(ProductRow)` so the row shape cannot drift.
  The write path and the seed both persist through it — do not add a second upsert.
- **Two read paths, two consumers.** `ProductService` (JPA `ProductRepository`) serves
  the raw `/api/product` surface; `ProductSource` + the per-kind `*Source` serve the
  wire-shaped carrier surface the domain pages read. Both read the same `product` table —
  pick by which shape the caller consumes.
- **Write = validate then upsert.** `ProductWrites` runs the row's `specs` through its
  kind's contract (`SpecValidator`, D22) before calling the store; a violation is a 400,
  not a 500.
- **Tolerant reads (D22).** A missing or malformed JSONB section degrades to the
  null / empty value instead of failing the list — the type-safety net is the write path,
  not the reader.
- **Media is the edge's job.** A product's media ids live in `references->media` and are
  managed by `ProductMedia`; the product store deliberately preserves `references` on
  re-upsert so the two never fight over the section.
- **A base row's id IS its product id.** The content id and the product UUID are the same
  UUID; a plain post, an occasion, and an errand base all live as a base row, and the
  plain-post surface excludes an errand's base through its ticket (`errandBaseIds`).

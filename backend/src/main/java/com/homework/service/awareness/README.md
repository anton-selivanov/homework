# `service/awareness` — in-memory content caches

The app's in-memory read-models for content that is *derived* from post/errand/occasion
text: the SmartLinks graph, the errand auto-report index, and the comment index. All
three follow one protocol: **built lazily on the first read, then maintained by
deltas applied after commit** (never from uncommitted state).

> The full design — the `ContentModel` write-path ADR, the report mechanism, the
> delete cascades — is owned by [`../../ARCHITECTURE.md`](../../../../../../../ARCHITECTURE.md).
> This README only lists the package and its local rules.

## Layout

| Package | File | Role |
| --- | --- | --- |
| `awareness` | `ContentModel` | The **only** write path to the three caches (write-only facade; "what changed" → fan-out). |
| `awareness/references` | `ReferenceIndex` | Generic SmartLinks graph: `referencesTo` / `referencesFrom` across posts, errands, occasions. |
| `awareness/reports` | `ReportGrammar` | Pure grammar for the report pin marker + `[Proof]` link (no entity/Spring types). |
| | `ReportIndex` | Report read-model: which posts are reports, which errand owns each, newest per errand, proof post. |
| | `ReportRenderer` | Builds per-kind report bodies (SIMPLE checklist, QUIZ attempts, HABIT streak). |
| | `ReportService` | Report lifecycle: create/refresh, latest-report id, feed scoping, delete-on-errand-delete. |
| | `QuizReportAssembler` | Renders the QUIZ "latest attempt" detail section. |
| `awareness/comments` | `CommentIndex` | Comment index: which posts are comments, their parent entity, and comments per parent. |
| | `CommentReads` | The shared comment-thread read core both comment surfaces reuse: the reply-graph expansion, the one batched fetch (`PostSource.rawByIds`), and the oldest-first order. |

## Local rules

- **Writes only through `ContentModel`** — domain services never call a cache's
  `upsert`/`remove` directly. One-directional: `awareness` → its cache packages; the
  domain packages never depend on cache packages back.
- **Deltas are deferred** via `util/AfterCommit` (`afterCompletion(STATUS_COMMITTED)`);
  a rolled-back transaction must never touch a cache. If you add a cache, route it
  through `ContentModel` + `AfterCommit` and keep this table accurate.
- **Reads stay with the owning domain** (the read-side semantics live next to the
  query), not in `ContentModel`.
- **Single process only.** The caches are per-JVM in-memory state maintained by
  in-process deltas — the deployment target is one backend instance. Don't introduce
  a second instance without re-deriving this.
- **`ReportGrammar` stays pure** — the index and the renderer share it; no entity or
  Spring types in that file.

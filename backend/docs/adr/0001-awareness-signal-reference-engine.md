# ADR 0001 — The Awareness engine: signals, references, and the content model

- **Status:** Accepted
- **Date:** 2026-11-02
- **Deciders:** the maintainer

## Context

The backend carried three small packages whose names described a *surface* (a
"report", a "link", an "index") rather than the *job they do together*:

| Old package    | Classes                                                                                        | What it actually is |
| -------------- | ---------------------------------------------------------------------------------------------- | ------------------- |
| `service.report` | `ErrandReportService`, `ErrandReport`, `ReportIndex`, `ReportRenderer`, `QuizReportAssembler` | A **coordination / notification engine**: when a student does work (a SIMPLE task, a QUIZ pass, a HABIT streak) it mints/refreshes a machine-maintained *signal post* so a teacher can see "what happened, who did it, when" — and can later be nudged. |
| `service.link`     | `CrossLinkIndex`                                                                                 | A **reference index**: the in-memory "who links to whom" smartlinks graph over all markdown content. |
| `service.index`    | `ContentIndexMaintainer`                                                                         | The single **write path** that fans a "what changed" delta out to both caches after the DB commit. |

The names were misleading in two ways:

1. **`report`** implied a final, user-facing document. It is not — the "report post" is
   an *input to the learning loop* (a durable, scoreable record of one completed
   action), i.e. a **signal** the system emits for coordination.
2. **`index`** (both of them) reads as a generic utility, so the three packages looked
   like ad-hoc helpers rather than one coherent domain.

All three share one substrate: a pair of in-memory caches that are built once and then
maintained by *deltas applied after commit* (via `util/AfterCommit`). That substrate is
valuable — it is what keeps the "who did what, and what references what" state
consistent without a content scan per request — and was worth keeping.

## Decision

Consolidate the three packages into one domain, `com.homework.service.awareness`,
with two named concerns and the shared write path, and rename the classes to describe
their true role:

```text
service/awareness/
├── ContentModel            ← service.index.ContentIndexMaintainer   (delta-cache write path)
├── references/
│   └── ReferenceIndex      ← service.link.CrossLinkIndex            (smartlinks "who links to whom")
└── signals/
    ├── SignalService       ← service.report.ErrandReportService     (signal lifecycle)
    ├── SignalIndex         ← service.report.ReportIndex             (signal pins)
    ├── SignalRenderer      ← service.report.ReportRenderer          (signal bodies)
    ├── SignalGrammar       ← service.report.ErrandReport            (marker + proof-link grammar)
    └── QuizSignalAssembler ← service.report.QuizReportAssembler     (QUIZ detail section)
```

`util/AfterCommit` stays in `util` — it is a generic Spring transaction helper, not part
of the awareness domain; the two caches reference it one-way.

## What deliberately did NOT change (data-safe)

This refactor is **structural / naming only**. Nothing on the wire or on disk changes:

- The marker byte-string is unchanged: `<!-- errand-report:N -->` (the value of
  `SignalGrammar.MARKER_PREFIX`). Existing signal posts keep parsing — **no migration**.
- The proof-link grammar is unchanged: `[Proof](/posts/N)`.
- The response field `PostResponse.isErrandReport` and the query param
  `?includeErrandReports=` are unchanged (frontend contract).
- All public **method names** are unchanged (`upsertSimpleReport`, `isReportPost`,
  `reportPostIdsForViewer`, …) — only the *class* names moved.
- Behavior, transaction boundaries, and the delta-after-commit semantics are unchanged.

## Vocabulary

- **report** is the user-facing word — post titles, the report body, the `*Report` method
  names, and the `reportService` fields.
- **signal** is the internal term — the package, the index, and the service class.
- They name the same mechanism (a durable "something happened" record). Both stay: the
  marker is a public, forward-compatible string and the method names are stable public API,
  so renaming them would be churn without benefit.

## Consequences

- One domain, one mental model: **awareness = signals + references + the content model**.
- New readers no longer have to guess how `report` / `link` / `index` relate.
- The rename is discoverable in history: `git log` shows the `git mv` + mechanical
  rename, so the old names remain searchable.
- Cost: a one-time, mechanical, low-risk change across ~20 files and their tests; the
  full backend suite still passes (288 tests, 0 failures).

## Roadmap — why "signals" matters

A **signal** is a durable record that *something happened in the learning loop*. Today
the only consumer is the teacher's read of the signal post. The next step is to make the
same signal drive **notifications**:

- an **unread counter** per teacher ("3 new signals since you looked"),
- in-app / push notifications keyed off the `SignalService` upsert path — which already
  runs exactly once per completed action, the natural trigger point,
- per-viewer "seen" state so a signal can be *delivered* and then *dismissed*.

Because signals are minted/refreshed by a single service at a single commit boundary,
adding a notification fan-out there is a one-place change — the same "one write path"
property that made `ContentModel` worth keeping. This ADR is the foundation for that
work; no notification code is added here.

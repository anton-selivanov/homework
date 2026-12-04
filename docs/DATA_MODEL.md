# Data Model — 5-table + product-kinds

> **Status:** ✅ **Locked — the spec / ADR for the 5-table + product-kinds model** (refactor
> plan 6.2, 2026-11-23). The cutover happened: all nine legacy tables are dropped
> and the backend implements this model. `backend/ARCHITECTURE.md` owns the
> *operational* view (what the code does with the model) and points here as the
> source of truth; it deliberately does not copy this file's tables and
> principles. This file stays the living record of the model — §10 (Decision log)
> and §11 (Open questions) remain its running record.
>
> **Legend:** ✅ locked · 🟡 in discussion · ❓ open · 📌 proposed
>
> **How to use this file:** treat every section as a candidate decision. Edit in
> place, and keep the **Decision log** (§10) and **Open questions** (§11) as the
> running record of agreed decisions and open items.

---

## 0. Why we're doing this

The app has grown into 11 tables where several overlap: `Post` / `Occasion` /
`ErrandTask` are all "a bit of material"; `Quiz` / `QuizQuestion` / `ErrandTask` are
all "a kind of task"; `Progress` and `AuditLog` are both "things that happened." That
produced the **sin of over-generalization**: a new idea = new table + columns +
service + DTO + frontend form — the "contradictory, hard to understand, error-prone"
spiral to avoid.

For a **green-field app whose object-types keep growing** (lesson → contest → course
→ deck → portfolio), flexibility is a *feature*, not a sin. So we replace
**"one table per type"** with:

> **a fixed skeleton (typed, queryable) + a flexible flesh (JSONB `specs`) + a
> governed by productkinds (the set of object types, as Java types the backend enforces).**

A full re-architecture is justifiable now precisely because the current data model
is not yet something to demonstrate.

---

## 1. The model — two axes, three concepts

Two orthogonal axes (plus a transfer), not a tree:

| Axis | Meaning | ProductTypeRegistry |
| --- | --- | --- |
| **A — Human-written** | A person *authored* it | **Product** — atomic (post, question) *or* composed (subject, quiz); one table, split by `kinds` |
| **B — Machine-written** | The app *recorded* it | **Record** (immutable fact) |
| **C — Transfer** | Control/credit moves, time-bounded | **Assignment** (the ticket) |

Three concepts + two anchors (Person, Media):

| Concept | One line | Replaces today |
| --- | --- | --- |
| **Product** | A creation — *atomic* (a word or file) or *composed* (a stable bundle with rules); **one table**, distinguished by `kinds` | Post, Occasion, Question, Task (+ Comment, Answer, Proof) **and** Subject, Quiz (+ Book, Course) |
| **Assignment** | A time-bounded ticket: *what* to whom, *from* whom, by when, what at stake | Errand |
| **Record** | A machine-written, immutable fact about an action | Progress, AuditLog |
| *Person* (anchor) | An actor; `permissions` + social/workflow `roles` | User |
| *Media* (anchor) | A binary file attached to a product | Media |

> **Why one table for content *and* product:** they have the *same columns* — an
> atomic post and a composed quiz are both `name` + `kinds` + `authors` + `subjects` +
> `body` + `references` + `specs`. The difference (atomic vs. composed) is a **`kinds`
> value, not a table.** Merging deletes the whole content↔product boundary class of bugs.

**The boundary (product vs. assignment):**

> A product is always just a *creation* — it doesn't know whether it "needs a
> response." That is **virtual**: a product is *answerable* exactly when an
> **assignment** points at it. The same question is a reference until someone assigns
> it, a request after. So the signal lives on *the existence of an assignment*, not on
> a flag in the product — the better home for it.

## 2. Diagram

### 2.1 Entity map (the skeleton)

```mermaid
erDiagram
    PERSON ||--o{ PRODUCT : "authored · owns"
    PRODUCT ||--o{ PRODUCT : "parent · files-under · references"
    PRODUCT }o--o{ MEDIA : "uses (references.media)"
    PERSON ||--o{ ASSIGNMENT : "assignee · owner"
    ASSIGNMENT }o--o| PRODUCT : "applies · draws-from"
    ASSIGNMENT ||--o{ RECORD : "discharged-by"
    PERSON ||--o{ RECORD : "actor"
    PRODUCT ||--o{ RECORD : "about"

    PRODUCT {
        uuid id PK
        text name
        jsonb kinds
        jsonb authors 
        jsonb subjects
        jsonb references
        text body
        jsonb specs
        timestamptz created
        timestamptz updated
    }
    ASSIGNMENT {
        uuid id PK
        text name
        jsonb kinds
        jsonb authors 
        jsonb references
        uuid assignee FK
        jsonb specs
        timestamptz created
        timestamptz updated
    }
    RECORD {
        uuid id PK
        text event
        uuid actor FK
        jsonb details
        timestamptz occurred
    }
    PERSON {
        uuid id PK
        jsonb name
        jsonb password
        jsonb permissions
        jsonb roles
        jsonb settings
        timestamptz registered
        timestamptz updated
    }
    MEDIA {
        uuid id PK
        text url
        text alt
        timestamptz uploaded
    }
```

### 2.2 An action becomes rows (the payoff)

> "Alice takes a 5-question quiz and gets 4 right."

```mermaid
flowchart LR
  Q["product · kinds=[question] (x5)"]
  QUIZ["product · kinds=[quiz]"]
  A["assignment · quiz-take<br/>to Alice · from Teacher<br/>due 5pm"]
  ANS["product · kinds=[answer] (x4)"]
  R["record · score {score:4, total:5}"]
  QUIZ -->|specs/references| Q
  A -->|references| Q
  A -->|references| QUIZ
  A -->|discharged-by| R
  ANS -->|references| Q
  R -->|details.answers| ANS
```

One action → a few rows across the `product`, `assignment`, and `record` tables,
**with no state machine and no `progress` column to keep in sync** — the "done" is
simply the existence of a `record`.

## 3. The six principles (develop *against* these)

1. **Fixed skeleton, flexible flesh.** A small set of *typed, indexed* core columns
   on every row; kind-specific data in a `specs` JSONB. Core queries stay fast and
   typed; new kinds stay pure data.
2. **Adding a kind is small and self-contained.** A kind (contest, course, deck) =
   **one Java type + one doc + a seed** — it **reuses shared workflows**. No new
   table, column, or service; the engine is kind-agnostic; the blast radius is limited
   to the kind + the registry line.
3. **The kind types are the schema.** Every field in `specs` should be *declared* by
   that kind's Java type, and the backend **validates on write**. A **multi-kind** row
   validates as the **union** of its kinds' fields (mix specs freely; **common keys**
   shared by several kinds are declared once, not duplicated). An undeclared field is
   a bug — *except* small free-form **pockets** (a few name-value pairs inside a
   `specs` field) may hold specifics. The line: junk is tolerated *in pockets*, never
   on the main tables/fields.
4. **Three verbs, not N tables.** Every row is a *product* (a creation — atomic or
   composed), an *assignment* (a ticket), or a *record* (a fact). Workflows are
   *combinations* of these three — the model stays bounded as kinds grow.
5. **The ball is explicit.** An assignment carries *who / what / when* —
   `assignee` is a first-class column; the *what* (a product) is a `references` edge
   and the *when* is `due` in `specs`. A response *discharges* it and leaves a record.
   **State = derived (records + due) or a `specs` field — never a loose mutable column.**
6. **Records are immutable; person-edges are typed, thing-edges are data.** Machine
   facts are append-only (corrections are *new* records). The *person* edges
   (`assignee`, `actor`) are real FK columns; the *thing* edges (composition, links,
   "about") live in governed `references`/`details` JSONB. **No generic link table.**

> **The boundary we keep:** overgeneralizing *kinds* (object types) = **good** —
> that's the whole point. Overgeneralizing into a *generic link table* = **still bad**
> — `assignment` and `record` stay typed tables, and thing-edges live in governed
> `references`/`details` (declared by productkinds), not a free-form `link(source, target,
> kind)` table. Different axes.

## 4. Table structures (the contract)

> `specs` = the flexible flesh (governed by productkinds, §5). **Query rule:** `start` /
> `end` / `due` live in `specs` behind a **GIN index**; we promote a spec field
> to a **real column only when** it becomes a proven cross-kind hot query.
>
> **Timestamps** — `registered`, `created`, `updated`, `occurred`, `uploaded` are
> **set by the app** (the backend, `now()` by default) and are **not user-editable**.
> **Naming:** drop the `At` suffix where it doesn't clash with a reserved word
> (`created`, not `createdAt`; `start`, not `startAt`). **Requiredness** of `name` /
> `due`, and the ≥1 list rules, is **per-kind** — declared in the kind type and
> enforced by the backend, *not* a DB `NOT NULL`.

### 4.1 `person` — the actor

> **Naming:** camelCase, short words, no `snake_case`. A person carries several *names*
> and several *roles* — not one of each.

| Column | Type | What can be stored |
| --- | --- | --- |
| id | uuid pk | — |
| name | jsonb | `{login, official, nick}` — the sign-in handle + display names. `login` is unique via an **expression index** on `(name->>'login')` (was `username` + `display_name` + `nickname`) |
| password | jsonb | `{algorithm, hash, prevHashes[], resetToken?, resetTokenExpiry?}` — a **section**, not a scalar: current hash + prior hashes (change-password policy) + a self-service reset token & expiry (was `password_hash`) |
| permissions | jsonb | the **access** grant the enforcer reads: `{role: admin\|editor\|reader, active?, parent?}` (was `role` + `active` + `parent`) |
| roles | jsonb | **social/workflow** roles: `["teacher","referee", …]` (was `tags`) |
| contacts | jsonb | reachability: `{email?, phone?, …}` (was `email`) |
| settings | jsonb | prefs (theme, default subject, `revealName`, …) |
| registered / updated | timestamptz | `registered` = account created (auto-set `now()`, **NOT NULL**); `updated` on edit — both app-managed |

> **`permissions` vs `roles`:** `permissions` is the *access* grant the enforcer reads
> (admin ⊃ editor ⊃ reader) — access concerns like the `parent` flag (parents see all
> content) ride here. `roles` is an *open* list of social/workflow hats a person
> wears (teacher, referee, …) — the same "kinds-as-a-list" idea used on product.
>
> **`name` and `password` are JSON on purpose:** a person has *several* names, and the
> credential area carries *several* things (current hash, history, a reset token). The
> product-kinds stays clean by keeping them governed sections. **Indexability is a DB concern** —
> `login`'s uniqueness is an expression index on `(name->>'login')`, not a reason to
> reshape the model.

### 4.2 `product` — the creation (atomic *or* composed)

Absorbs **post, occasion, question, task** (atomic) *and* **subject, quiz, book,
course** (composed) — they share the *same columns*, so they're **one table split by
`kinds`** (comment, answer, proof are kinds too).

| Column | Type | What can be stored |
| --- | --- | --- |
| id | uuid pk | — |
| kinds | jsonb (list) | **required, ≥1** — a `kind` is *how the object can be used/parsed*; a list, like `roles`: `["question"]`, `["post","lesson"]`, `["quiz"]` |
| name | text | heading / title — **optional in general; required for some kinds** (declared by the def) |
| body | text/md | the creation (the words); null for pure-file products |
| authors | jsonb (list) | **required, ≥1** — who made it; a list of person refs (was `author_id`) |
| subjects | jsonb (list) | **required, ≥1** — filed under subject(s); a list of product refs (was `subject_id`) |
| references | jsonb (list) | **composition + links + media, for machine convenience**: `members` (`[{id, order}]` for quiz/book/course), loose body links, and `media: [ids]` (the files it uses — the product→media edge). They may **duplicate** the primary user-facing references in `body` — the point is fast, queryable edges (no join table) |
| specs | jsonb | the kind-specific flesh; governed by productkinds (§5) |
| created / updated | timestamptz | app-managed (not user-editable) |

> **One table, two shapes.** An *atomic* product (post, question, answer) has a `body`
> and no `references.members`; a *composed* product (quiz, book, course) has
> `references.members` and may have little/no `body`. Hierarchy (subject→subject,
> course→module) is a `references` edge, not a `parent` column. **`members` and
> `parent` are data (in `references`), not columns** — that's what let content and
> product collapse into one table.
>
> **Many-to-many, reference on the product side:** a person can author several
> products and a product several authors (`authors` is a list); a product can use
> several `media` and one `media` can serve several products (`references.media` is a
> list). The **reference always points product→person / product→media** — never the
> reverse.

**What `specs` can hold** (per kind; productkinds governs it, §5):

| kinds | `specs` can hold |
| --- | --- |
| `post` | `{ tags:[], related:[] }` (often empty) |
| `occasion` | `{ start, end, allDay, color, location, rrule }` |
| `question` | `{ type, options:[{key,label}], correct, scorer, weight }` |
| `task` | `{ weight, checklist:[], deliverableMedia }` |
| `comment` | `{}` (the "who it's about" is a body link / `references`) |
| `answer` | `{ value }` |
| `proof` | `{ note }` (the evidence file is a `media` row + a body link) |
| `subject` | `{ color, visibility: public\|family\|private, order, isHome }` |
| `quiz` | `{ scorer: sum\|exact\|partial, passThreshold, shuffle, attempts, timeLimitMin }` |
| `book` | `{ coverMedia, pageMode }` |
| `course` | `{ level, schedule:[{productId, dueOffset}] }` |

**Removed on purpose:**
- ~~`requiresResponse`~~ — **not a flag.** Whether a product needs a response is
  *virtual*: it's answerable exactly when an **assignment** points at it (§1, §6).
- ~~`status`~~ — mutable state is junk; state, when needed, is *derived* or a `record`
  (or a `specs` field a kind declares), not a column to keep in sync.
- ~~`kind` (singular) / `owner` / `parent` / `members` / `description`~~ — folded into
  `kinds` (a list), `authors`, and the governed `references` list.

### 4.3 `assignment` — the ticket (the ball, time-bounded)

Absorbs **errand**. The ball lives here: **`assignee` is a first-class column**; the
*what* (a product, in `references`) and the *when* (`due`) are governed
`specs`/`references`. The **obligation is the *category* the kind belongs to**
(task/quiz/question) — **not a named field**: the word "obligation" is too harsh,
especially for small kids, so the per-kind name (task, question, …) carries it.

| Column | Type | What can be stored |
| --- | --- | --- |
| id | uuid pk | — |
| kinds | jsonb (list) | **required, ≥1** — `quiz-take` · `task-do` · `habit` · `contest-entry` · `appointment` · … |
| name | text | **optional in general; required for some kinds** (declared by the def) |
| authors | jsonb (list) | **required, ≥1** — who set it up (the assigner) |
| **assignee** | **fk person** | **required** — an assignment *without* an assignee makes no business sense; who the ball is with (the "to") — the one *typed* edge |
| references | jsonb (list) | the product(s) it *applies to* / *draws from* (the "what"/"from") |
| specs | jsonb | `{ due?, recurrence:{rrule,cadence}, … }` — `due` is **optional in general; required for some kinds**. (No `role`/`obligation`/`credit` — the *kind* is the obligation.) |
| created / updated | timestamptz | app-managed (not user-editable) |

> **What happened to the old "ball" columns?** `content`/`product`/`owner` are
> **data, not columns** now: the *what/from* are `references` (product ids), the
> *when* is `due` in `specs`. Only `assignee` (the person) stays a typed FK — it's the
> one edge the ball lifecycle *must* query. Same rule as P6: **person-edges typed,
> thing-edges data.**

> Clean separation: **product = the what & from · assignment = the to + when + why +
> owed · record = the result.** No concept does another's job.

### 4.4 `record` — the autofact (machine-written, immutable)

Absorbs **progress, log**. **No `updated`, no update endpoint — append-only** (P6).
A `record` does **not** rely on the product staying frozen — when it needs a stable
snapshot it **copies the product body into `details`**, guaranteeing immutability on
its own.

| Column | Type | What can be stored |
| --- | --- | --- |
| id | uuid pk | — |
| event | text idx | the fact name: `score` · `submission` · `completion` · `login` · `state` · … |
| **actor** | **fk person** | who did it (null for system events) — the one *typed* edge |
| details | jsonb | the fact itself **and** its references (the `assignmentId` it discharges, the `productId`s it's about) — may **copy a product's body** for a stable, immutable snapshot |
| occurred | timestamptz | (immutable; app-set, not user-editable) |

| event | `details` can hold |
| --- | --- |
| `score` | `{ points, correct, total, pass, assignmentId, productId }` |
| `submission` | `{ answers:[{ productId, value }], submitted, assignmentId }` |
| `completion` | `{ durationMin, streak, assignmentId }` |
| `login` | `{ ip, device }` |
| `state` | `{ from, to, note, targetId }` |

> **What happened to the `assignment`/`content` FKs?** They're now **`details`** (the
> `assignmentId` / `productId` the fact is about) — "thing-edges are data" (P6). Only
> `actor` (the person) stays a typed FK. The `Progress.answers` re-keying problem still
> **disappears**: an answer references its question by an explicit `productId`, not a
> positional index.

### 4.5 `media` — the file (a pluggable port, not a core concept)

`media` is the *unusual* one: a file may later live **entirely outside** the app and
DB (object storage, a CDN, another system). Treat `media` as a **port/interface** to
external systems that don't understand our products or data model at all — it is not
one of the three conceptual axes. It has **no `product` FK**: the reference points the
*other* way — a product lists the files it uses (`references.media`), so one `media`
can serve several products and one product can use several (M2M, reference on the
product side).

| Column | Type | What can be stored |
| --- | --- | --- |
| id | uuid pk | — |
| url | text | where the bytes live (app-local or external) |
| alt | text | — |
| uploaded | timestamptz | auto-set (`now()`), NOT NULL — when the file was uploaded |

> Kept separate because a file is a different *artifact* than a text creation, and it
> is the part most likely to be **externalized** later.
> *(Optional: fold into `product` kind=`file` with `specs.url` to reach 4 tables —
> see decision D6 in §10.)*

### 4.6 Indexes & derived (technical) objects

> More may be added as needed. **Technical, performance-only objects** (indexes,
> generated columns, derived tables) are *not* user-managed and *not* part of the data
> model. To make that unmistakable, they're **set apart from the primary tables** —
> either in a dedicated **`perf` schema** or with a clear **`_derived` suffix**. They
> are **dependent & auto-recalculated** when the primary table changes; none of them
> changes what a row *means*.

- **Unique:** `person` → expression index on `(name->>'login')`.
- **Lookups:** `product(kinds)`, `assignment(assignee)`, `record(event)`, `record(actor)`,
  `product.references` (media ids).
- **Arrays/JSONB (GIN)** on `product.references`, `product.specs`, `assignment.specs`,
  `record.details` for the queryable fields (due/end, member ids, answer ids, the
  `assignmentId`/`productId` references).
- **Derived (in `perf`, justified):**
  - `perf.assignment_due` — a **generated column** from `assignment.specs.due` + a b-tree:
    "what's due this week" is a hot *range* query; keeps `specs` clean and gives a b-tree
    scan instead of a GIN probe.
  - `perf.product_by_subject` (GIN) — "everything under subject X" is the core curriculum
    query.

## 5. The product-kinds registry — kind definitions (JVM-typed, no DSL)

The **product-kinds** is the set of **kind definitions** — one per kind. A kind is *the schema
for the `specs`, its allowed members/references, its workflow, and its permissions.*
This is still the direct answer to *"I want more products / assignments / records later
without rebuilding"* — but the mechanisms changed:

**ProductTypeRegistry are Java types on the backend, not a data DSL.** The JVM manages the types and
the backend does the full validation anyway — so a kind is a small **Java type**
(a `record`/class) + a doc. **Not** a row in a `catalog` table, **not** a hand-invented
JSON meta-schema, **no per-kind plugins, no per-kind parsers.** Adding/changing a kind
is a **rebuild** — fine for the JVM (no runtime plugin loading, no drift).

**Compartmentalize the blast radius.** A new kind is a **self-contained** addition —
one type + one doc + a registry line — and it **reuses shared building blocks**
(basic workflows, common validators, common spec keys) instead of re-deriving them.
New kinds *compound* the existing primitives rather than rippling through the system.

**Docs describe each kind — and can be *visible as products*.** Each kind's doc may be
**seeded as a product** (in a test/dev seed) so the product-kinds registry is browsable in the app. Docs
are updated from time to time as kinds evolve.

**`specs` stays JSONB in the DB** (flexible, forward-compatible); the Java type is the
*contract* that validates it. A **multi-kind** row (e.g. `kinds=["post","lesson"]`)
validates as the **union** of its kinds' fields, and **common keys** shared by several
kinds are declared once, not duplicated.

### 5.1 A kind is a Java type (the backend is the authority)

```java
// One kind = one small, self-contained Java type. No DSL, no per-kind plugin/parser.
// The JVM types it; the backend validates against it; a change is a (re)build.

interface Kind<T> {
    String id();                       // "quiz"
    T      specs();                    // the governed spec (Java-typed -> serialized to `specs` JSONB)
    MemberSpec members();              // composed kinds: the allowed member kinds
    Refs   references();               // allowed thing-edges (media, links)
    Workflow  workflow();              // a SHARED, reusable workflow (not re-derived)
    Permissions perms();               // a SHARED permission matrix
}

record QuizSpec(                       // the governed spec - plain Java types
    Scorer scorer,                    // enum: SUM | EXACT | PARTIAL
    double passThreshold,             // 0..1
    boolean shuffle,
    int attempts
) {}
```

Same shape as the old meta-schema (`specs`, `members`, `references`, `workflow`,
`permissions`) — but it's **Java**, so the compiler + the backend own it. `specs` is a
thin wrapper over JSONB, so the *column* stays flexible & forward-compatible while the
type gives validation, labels, and defaults for free.

### 5.2 A full kind (a quiz) as Java — reusing shared building blocks

```java
public final class Quiz implements Kind<QuizSpec> {
    public String id()           { return "quiz"; }
    public QuizSpec specs()      { return new QuizSpec(SUM, 0.6, false, 1); }
    public MemberSpec members()  { return MemberSpec.required(List.of("question")); }
    public Workflow  workflow()  { return Workflows.publish(); }    // SHARED draft->published->retired
    public Permissions perms()   { return Perms.editorWrites.readerResponds(); } // SHARED
}

// Registering the kind = one line. No new table, service, or form.
KINDS.register(Quiz::new);
```

Read that and you've *got* the quiz — its fields, what it's made of, its states
(**reused** `Workflows.publish()`, not re-declared), who may do what (**reused**
`Perms`) — the *whole* thing is one self-contained type with a **limited blast
radius**. That's the payoff: new kinds **compound** shared primitives.

### 5.3 Integrity is *layered* (not "type safety moves to runtime")

Type safety does **not** move to runtime — the bulk of constraints are enforced where
they're cheapest and strongest, each layer trusting the one above:

| Layer | Enforced by | Catches |
| --- | --- | --- |
| **Common integrity** | **the DB** (NOT NULL, FKs, uniqueness) | `assignee` set; `name.login` unique; FKs valid — *but we don't ask the DB for business logic* |
| **Kind & workflow integrity** | **the backend** (JVM — the per-kind Java types + shared workflows/validators) | an undeclared `specs` field (P3); `kinds` ≥1; a legal state transition |
| **Test-time** | **tests + the test seed** | a broken kind definition fails the test seed *before* it can reach a user |
| **UX / presentational** | **the frontend** (the design system renders forms from the def) | required fields, formats, inline hints |

**Little validation on the frontend.** The FE does cheap, local checks and then
*sends to the backend for validation*; the **backend does the full validation** before
persisting. **Treat the DB as an external plugin** — *don't* rely on it to enforce
business rules, and **re-check what it returns** on the backend.

## 6. Policies & constraints

> **Where each rule is enforced:** common integrity → **DB**; kind & workflow
> integrity → **backend**; test-time → **the test seed**; UX → **frontend** (§5.3).
> The DB is an *external plugin*: it guarantees structure, not business logic.

**Integrity (the app enforces what the DB can't — the flesh is JSONB):**
- A product is *answerable* exactly when an `assignment` points at it — never a flag
  on the product (§1).
- A product's `references` (members/links) must point at products of an *allowed kind*
  (from the kind def's `members.kinds` / `references.kinds`).
- An `assignment` names an `assignee` (typed) and its target(s) in `references` (the
  product(s) it applies to / draws from).
- A `submission`/`score` record names its `assignmentId` / `productId` in `details`.

**The ball lifecycle (P5):**
`assignment(active, ball to assignee, `due` set)` → **assignee
responds** = a *product* (the answer/proof) + a *record* (the score/completion) →
the `assignment` closes (`done` / `missed`) → **the record is the durable fact**.
Recurring (habit) → each completion is a new `record`; the **streak is derived from
records**, not a mutable counter.

**Permissions (`permissions.role` × action × domain):**
- `editor+` create products; `reader` views within a subject's `visibility`
  (generalizes today's parent/kid rule to the product level).
- `editor+` creates assignments; the **assignee** (any role, even reader) responds;
  contextual power (e.g. grading) comes from **permissions** (D35), not a per-assignment
  `role`.
- Records: a person may write *their own* response-records; `admin` reads all;
  **nobody edits any** (P6).

**Catalog governance (P3 — the anti-junkyard rule):**
- Only `editor+` (or `admin`) adds/edits kind defs; defs are **versioned**; changing
  a def does **not** rewrite existing rows (their `specs` is a snapshot) →
  forward-compatible.
- **No undeclared `specs` field on the main structure** — the validator rejects it.
  *Tolerated:* small free-form **pockets** (a few name-value pairs) inside a `specs`
  field, for specifics — junk lives in pockets, never on the main tables/fields.

**Seeding (D25):**
- **The app launches WITHOUT seeding** by default. Seeding is an **admin-only action**
  (a button in settings) that **seeds or drops** seed content in/out of the db.
- Seed files live in a **named folder**; selective runs = **rename** non-run files or
  move them out of that folder. Seed content is **flagged in `specs`** so it can be
  identified and dropped cleanly.

**Immutability + audit:** current state, when a kind needs it, is a **`specs` field**
(declared by productkinds) — queryable via GIN; the *trail* = `record` rows of event
`state` (auditable). Best of both, no loose `status` column.

---

## 7. Adding a new study object (the standing recipe)

1. **Pick the axis** (P4): a *product* (atomic or composed)? an *assignment*
   (the ticket)? a *record* (the fact)?
2. **Write one kind type** (Java): its `specs`, `members` (if composed),
   `references`, `workflow`, `permissions` — **reusing shared workflows/validators**
   where they exist.
3. **Register it** (one line) + **add a seed**, then rebuild.
4. **Done.** The engine now validates its `specs`, enforces its `workflow`,
   checks its `permissions`, composes its `members`. **No new table, column,
   service, or component — and the blast radius is just this type + the registry.**

**Example — a contest, a type we haven't built, in two JSON objects:**

```json
{
  "kind": "contest", "domain": "product", "label": "Contest",
  "specs": { "prize":{"type":"text"}, "entryDeadline":{"type":"datetime"}, "rulesMd":{"type":"markdown"} },
  "workflow": ["draft","open","closed","judged"],
  "transitions": [["draft","open"],["open","closed"],["closed","judged"]],
  "permissions": { "create": "editor", "respond": "reader" }
}
{
  "kind": "contest-entry", "domain": "assignment", "label": "Contest Entry",
  "specs": { "entryNote":{"type":"text"} },
  "permissions": { "respond": "reader" }
}
```

A contest is a **product** (atomic kind); an entry is an **assignment** (the ball goes
to a reader); the submission is a **product** (the entry) + a **record** (the
judgment/score). The *entire contest workflow is data* — that's the model paying off
for a type we've never coded.

## 8. Tradeoffs & the discipline that holds it

1. **Type safety is *layered*, not "moved to runtime."** The bulk of high-level
   constraints are enforced where they're strongest — **DB** (common integrity),
   **backend classes** (kind & workflow integrity), and **test time** (the test seed
   must pass) — with only a little left to runtime. The FE does light checks and
   defers to the **backend's full validation**. We **don't ask the DB for business
   logic** — it's an *external plugin*; we **re-check what it returns** on the backend.
2. **Queries into `specs` need GIN indexes** (calendar, due, search) — slower than a
   column. The right trade for a small, extensible app; honor it with GIN indexes +
   the promote-to-column escape hatch.
3. **The product-kinds registry is now a source of truth** → but it's **Java code**, so versioning
   (git), review, and "who-can-edit" come for free; the discipline is *where* kinds
   live and *which* shared primitives they reuse. §5 + §6 governance are the answer.
4. **The junkyard risk is *managed, not absolute*.** Junk is tolerated **in pockets**
   (small name-value pairs inside a `specs` field) for specifics; the kind types +
   validator keep the main structure clean. That's the line: *pockets yes, main
   tables/fields no.*

**DB views:** allowed to *demonstrate* an idea (a derived "due this week", a computed
`requiresResponse`), **not** for the backend query path — machines reading views adds
overcomplication. **Data & seeds (kept out of real user content):** split seeds by
purpose — **test seed** (exercises every kind; must pass the validators — this makes
"type safety at test time" real), **example seed** (nice sample content), and
**subject-related seed** (curriculum structure).

---

## 9. Migration & scope (phased)

This is a **full domain re-architecture**, not a table drop: every entity, service,
DTO, mapper, controller, the frontend types/api/pages, and an **11→5** data migration.
Code is clean and scale tiny, so it's very doable — but **weeks-scale, phased**, each
slice with a **guarded, idempotent** migration (the existing migrator pattern).

| Phase | Deliver |
| --- | --- |
| **1** | `product` (atomic *and* composed) + product-kinds (kind types) + `media` re-attach; posts/occasions/questions/tasks/subjects/quizzes in; read-path on `product` |
| **2** | `assignment` + `record`; errand→assignment, progress/log→record; the ball lifecycle |
| **3** | Frontend types/api/pages re-point; 11→5 data migration; decommission old tables |

**Good news:** polymorphic-read complexity **simplifies** (one `product` table +
`kinds` filter vs today's JOINED subtypes) and the `Progress.answers` re-keying
problem **disappears** (explicit `productId` references in `details`).

---

## 10. Decision log

| # | Decision | Status | Notes |
| --- | --- | --- | --- |
| D1 | **Five tables:** person, product, assignment, record, media | ✅ | the skeleton |
| D2 | **content + product merged** into one `product` table, split by `kinds` | ✅ | same columns; atomic vs composed is a `kinds` value, not a table |
| D3 | `requiresResponse` is **virtual** — answerable iff an assignment points at it | ✅ | not a product flag |
| D4 | ProductTypeRegistry = **Java types** (a kind is a small type + a doc), **not a data DSL** | ✅ | the JVM manages the types; the backend validates (D32) |
| D5 | ProductTypeRegistry storage: `catalog` **table** vs seeded `catalog.json` | ✅ | **superseded by D32** — kinds are Java types, not stored data |
| D6 | `media` stays a **standalone table** (not `product` kind=`file`) | ✅ | the externalization port |
| D7 | Queryable spec fields (start/end/due) **stay in `specs`**; the `perf` schema may add extracted query columns (start with `kinds`, then the kind's data) | ✅ | promote-to-column only if proven hot |
| D8 | Records are **append-only**; a correction = a **new record** (never edit a record) | ✅ | P6 |
| D9 | **Person-edges typed** (`assignee`, `actor`); **thing-edges data** (`references`/`details`) | ✅ | no generic link table |
| D10 | Per-assignment: `due` (datetime) in `specs` + `assignee` (typed FK). The **obligation is the *category* tasks/quizzes/questions fall under — *not* a named field** (per-kind friendly names; "obligation" is too harsh, especially for young learners) | ✅ | the "ball" as data |
| D11 | Validation = **per-kind Java types + shared workflows/validators** | ✅ | the backend is the authority; FE is light (D22) |
| D12 | **Naming** = camelCase, short words (no `snake_case`) | ✅ | `name`, `password`, `permissions`, `roles`, `kinds`, `authors`, `subjects` |
| D13 | `kinds`, `authors`, `subjects`, `roles` are **lists**, not single FKs | ✅ | multi-typed / multi-filed / multi-authored |
| D14 | `status` dropped everywhere (state = derived / `specs` field / `record`) | ✅ | no loose state column |
| D15 | `password` is a **JSON section** (hash + prevHashes + reset token/expiry); `login` stays in `name`, unique via **expression index** | ✅ | don't let indexability reshape the model |
| D16 | **`happened` → `occurred`**; timestamps (`created`/`updated`/`occurred`/`uploaded`) are **app-set, not user-editable** | ✅ | timestamps owned by the backend |
| D17 | **Requiredness:** product ≥1 `kind`+`author`+`subject`; assignment `assignee`+≥1 `author` required; `name`/`due` optional but **per-kind** required | ✅ | enforced by the backend (def), not DB NOT NULL |
| D18 | `product.references` = **technical machine-convenience edges** (may duplicate the user-facing refs in `body`) | ✅ | fast, queryable thing-edges |
| D19 | `record` **copies the product body** into `details` when it needs a stable snapshot (doesn't rely on the product staying frozen) | ✅ | immutability on its own |
| D20 | `media` is a **port/interface** — may be externalized (out of the db/app) later | ✅ | a pluggable boundary, not a core axis |
| D21 | ProductTypeRegistry are **Java types on the backend** (docs describe each kind; may be seeded as products); **no plugins/parsers**; a change = a rebuild | ✅ | see §5 |
| D22 | **Integrity is layered:** DB (common) · backend (kind + workflow) · test-time (test seed) · frontend (UX); **little FE validation**, full validation on backend | ✅ | corrects "type safety moves to runtime" |
| D23 | **Junk tolerated in pockets** (name-value pairs in a `specs` field), never on the main tables/fields | ✅ | softens P3 |
| D24 | **DB = external plugin** (no business logic from it; re-check what it returns); **views for demonstration only**, not the backend path | ✅ | keep the backend simple for machines |
| D25 | **Multiple seed files** in a named place (test · example · subject-related), named accordingly. **Default: the app launches WITHOUT seeding.** Seeding is an **admin-only button in settings** that **seeds or drops** seed content in/out of the db. Selective runs = **rename** non-run files or move them out of the seeded folder. Seed content is **flagged in `specs`** ("this is seed content") | ✅ | the test seed is the "type safety at test time" net |
| D26 | **Naming:** keep `assignment` (≈ ticket) and `record` (≈ fact/log/audit) — clearer as table names; concept nicknames stay in prose | ✅ | considered ticket/fact; chose these |
| D27 | **`media` has no `product` FK**; the reference is **product→media** (`references.media`); one `media` serves several products (M2M); `media.uploaded` (was `created`) | ✅ | the reference always points product→media |
| D28 | **`person.registered`** (auto `now()`, NOT NULL) + `updated` (was `createdAt`/`updatedAt`) | ✅ | a meaningful account-creation time |
| D29 | **Drop the `At` suffix** where it doesn't clash with a reserved word (`created`, `start`, `end`, `submitted`) | ✅ | camelCase kept |
| D30 | **Multi-kind** `specs` validate as the **union** of the kinds' fields; **common keys** shared by several kinds are declared once | ✅ | mixed specs legal; no duplication |
| D31 | **Technical objects** (indexes, generated columns, derived tables) live in a **`perf` schema / `_derived` suffix**, set apart from the primary tables | ✅ | dependent & auto-recalculated; not the data model |
| D32 | **ProductTypeRegistry = Java types** (a kind = one type + doc + registry line); **no DSL, no plugins/parsers**; a change = a rebuild; **compartmentalized blast radius**; **reuses shared workflows** | ✅ | the JVM manages the types; the backend validates |
| D33 | **Kind docs may be seeded as products** (test/dev seed) so the product-kinds registry is visible in-app; docs are updated over time | ✅ | "the docs are products" |
| D34 | **Soft delete** = a `specs.archived` flag (no `deletedAt` column); a **cleanup job later** may purge archived rows | ✅ | a specs field, not a column |
| D35 | **Permissions stay the JSON section for now** (admin/editor/reader + per-assignment roles); it has **room to develop** (RBAC matrix later) | ✅ | "keep now, develop later" |
| D36 | **Recurring = one assignment**; the **author edits it in place** (questions/quizzes/terms/descriptions) with **no per-period ticks**; the assignee's early/intermediate work is **saved as their own products** and **submitted → records** | ✅ | one ticket, many record submissions |

## 11. Open questions

- **D32** — **for now, nothing is extracted** — per-kind is enough to work with. The
  **planned shared set to enforce later** = the **subject validator**, the **parent
  validator**, and the **reference validator**.
- **D22** — the **shared set** is forming: the **autoreport workflow** (shared across
  quizzes, tasks, hobbies) + the **subject validator** and **references validator**
  (shared across nearly everything). Extract once they stabilize (D32).
- **D35** — the **later shape** of permissions beyond admin/editor/reader +
  per-assignment roles: an RBAC matrix? per-subject grants? *(Decided: **keep the
  JSON section now**; only the *shape of the growth* is open.)*

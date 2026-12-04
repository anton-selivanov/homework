-- The legacy `user` table is gone — refactor plan 6.1, slice 18: the account is the
-- `person` row (the 5-table model's actor table, created by the boot migrations). The
-- UserTableDropMigrator flushed the last legacy rows into `person` and dropped the
-- table; new account rows are written person-first (PersonWrites), and the ops
-- script (reset-users.sh) writes the person JSONB sections directly.
-- The account shape the app materializes from a person row:
--   name.login / name.nick          → username / nickname
--   password.algorithm / .hash      → password_hash (bcrypt)
--   permissions.role / .active      → role / active
--   permissions.parent              → parent
--   contacts.email                  → email
--   settings                        → settings
--   password.resetToken / Expiry    → reset_token / reset_token_expiry (reserved)

-- The legacy `post` base table is gone — refactor plan 6.1, slice 17: a content base
-- row (plain post, occasion, or errand base) is its `product` row (kind `["post"]` or
-- `["occasion"]`), and new base-row ids are UUIDs (allocated by the write path — no
-- sequence). `media` is ownerless (D27): the reference points the other way — the product
-- lists its files in `product."references"->media`.
CREATE TABLE IF NOT EXISTS public.media (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    url VARCHAR(1000) NOT NULL,
    alt_text VARCHAR(255)
);

-- ---------------------------------------------------------------------------
-- Errand domain (SIMPLE checklist / QUIZ / HABIT). The legacy `errand` subtype table
-- went with the 6.1 slice 14 drop — an errand is its ticket (the `assignment` row:
-- kind, assignee, quiz link, due, recurrence) + its `post` base row + the record
-- model's state (the 5-table model, created by the boot migrations). The quiz bank
-- (the reusable question bank + its questions) went with its own slice 15 drop —
-- it is product-primary now (its ids are UUIDs, allocated by the write path).
-- ---------------------------------------------------------------------------

-- The legacy `errand` subtype table is gone — refactor plan 6.1, slice 14: an errand
-- is its ticket (the `assignment` row) + its `post` base row + the record model's
-- state; the last legacy rows were flushed by the ErrandTableDropMigrator.

-- The legacy `quiz` + `question` tables are gone — refactor plan 6.1, slice 15: the
-- question bank is product-primary (its rows live in `product`, its ids are UUIDs
-- allocated by the write path).

-- The legacy `task` table (a SIMPLE errand's checklist) is gone — refactor plan 6.1,
-- slice 13: each checklist row now lives as a ["task"] product, and its ids are UUIDs
-- allocated by the write path.

-- The legacy `progress` table (an errand's work history) is gone — refactor plan 6.1,
-- slice 9: its rows live in the `record` model (the work history, P6).

-- ---------------------------------------------------------------------------
-- Schema-drift migrations (idempotent; safe on every startup). CREATE TABLE IF
-- NOT EXISTS does not alter existing tables, so these bring old DBs current.
-- ---------------------------------------------------------------------------
-- media.sort_order is unused now: order within a content item derives from media.id.
ALTER TABLE public.media DROP COLUMN IF EXISTS sort_order;
-- The legacy `user` drift (parent / settings / nickname columns + the alice/bob
-- parent flip) went with the 6.1 slice 18 drop — the account is the `person` row now,
-- and the flip lives in the UserTableDropMigrator (it must apply before the flush
-- copies the legacy rows, and re-applies idempotently to the person rows).
-- The question table is gone (6.1 slice 15) — its one-time scoring-redesign drift
-- (scorer_strategy / correct_answer) now applies inside the QuizTableDropMigrator's
-- guarded flush, only for the installs that still carry the legacy table.
-- habit merged into progress (score = current streak, total_count = longest streak,
-- updated_at = last completion day): the one-time migration renames submitted_at to
-- updated_at and copies/drops the habit table. It lives in ProgressSchemaMigrator
-- (service/errand) rather than here because Spring's schema.sql script parser cannot
-- split dollar-quoted PL/pgSQL blocks; it is guarded and a no-op on fresh DBs.
-- Quiz consolidation: the reusable bank was renamed qpool -> quiz, question.pool_id ->
-- quiz_id, and a QUIZ errand's link (pool + shuffle) moved from a separate `quiz`
-- junction table onto the errand (errand.quiz_id / errand.quiz_shuffle). It lives in
-- QuizSchemaMigrator (service/errand) for the same parser reason; guarded and a no-op
-- on fresh DBs (which create the new shape above).
-- The legacy `subject` table is gone — refactor plan 6.1, slice 16: subjects are
-- product-primary (their rows live in `product`, their ids are UUIDs allocated by the
-- write path). The `post.subject_id` column survives as a legacy id (no FK) until the
-- post drop slice — the product's `subjects` list is the source of truth.
-- task.done / task.proof_id moved onto the SIMPLE errand's single progress instance row's
-- answers JSONB (a TaskState array), mirroring how a QUIZ errand stores its per-question
-- answers. The guarded one-time migration (copies the values into a new/updated instance
-- row, then drops the two task columns) lives in TaskStateMigrator (service/errand) for
-- the same parser reason; guarded and a no-op on fresh DBs (which create the new shape
-- above).

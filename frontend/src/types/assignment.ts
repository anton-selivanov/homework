// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.

/**
 * One `assignment` row of the 5-table model (backend:
 * `dto/assignment.AssignmentResponse`, see `docs/DATA_MODEL.md` §4.3) — the ticket:
 * what (a product, in `references`) to whom (`assignee`), by when (`specs.due`).
 * Read via `api/assignments.ts`; staff-only like the legacy errands it re-points.
 *
 * Wire notes:
 *   - `id` is a UUID (legacy errand numeric ids are server-side only).
 *   - `kinds` carries the obligation (D10): `habit` / `quiz-take` / `task-do`.
 *   - `references` is the raw JSON list of product ids the ticket applies to /
 *     draws from; `specs` is the raw per-kind flesh (`{due?, recurrence?, ...}`).
 *   - `legacyId` is the step 5.3 slice 5 id bridge: the legacy errand id the row came
 *     from (null when the row has no legacy source). While the write path still travels
 *     the legacy endpoints, the page navigates, deletes and links by this id.
 */
export interface Assignment {
  /** UUID primary key. */
  id: string;
  /** The legacy errand id the row came from (the id bridge — today the row's own UUID,
   *  identical to `id`); null when the row has no legacy source. */
  legacyId?: string | null;
  /** The obligation kinds (e.g. `["habit"]`, `["quiz-take"]`, `["task-do"]`). */
  kinds: string[];
  /** Title (null when the row has none — requiredness is per-kind, D17). */
  name?: string | null;
  /** Who set it up — person ids (null when the row stores none). */
  authors?: number[] | null;
  /** Raw JSON list of product ids (the "what"/"from"). Opaque by design. */
  references?: unknown;
  /** Who the ball is with (the one typed edge) — a person id. */
  assignee: number;
  /** Raw per-kind JSON flesh (`{due?, recurrence?: {rrule, cadence}, ...}`). */
  specs?: unknown;
  /** Creation time (ISO-8601). */
  created: string;
  /** Last modification time (ISO-8601). */
  updated: string;
}

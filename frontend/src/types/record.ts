// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.

/**
 * One `record` row of the 5-table model (backend: `dto/record.RecordResponse`,
 * see `docs/DATA_MODEL.md` §4.4) — a machine-written, immutable autofact
 * (`score` / `submission` / `completion` / …). Read via `api/records.ts`;
 * append-only (P6): there is no update path.
 *
 * Named `RecordRow` (not `Record`) so importing it does not shadow the
 * TypeScript `Record<K, V>` utility type at page call sites.
 *
 * Wire notes:
 *   - `id` is a UUID.
 *   - `actor` is a person id, or null for system events.
 *   - `details` is the raw JSON fact (`{points, correct, total, pass,
 *     assignmentId, productId, ...}`) — opaque until narrowed on `event`.
 */
export interface RecordRow {
  /** UUID primary key. */
  id: string;
  /** The fact name (e.g. `score`, `submission`, `completion`). */
  event: string;
  /** Who did it — a person id (null for system events). */
  actor?: number | null;
  /** The raw JSON fact itself and its references. Opaque until narrowed on `event`. */
  details?: unknown;
  /** When it happened (ISO-8601, immutable). */
  occurred: string;
}

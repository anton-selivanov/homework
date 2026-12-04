/**
 * The shared narrowing rules of the 5-table read adapters
 * (`productMapping.ts`, `assignmentMapping.ts`).
 *
 * Both adapters narrow raw `product` / `assignment` rows (a UUID `id` +
 * per-kind opaque `specs` / `references` / `details` JSON) into the legacy
 * wire shapes the pages render, and while the write path still travels the
 * legacy endpoints the ids they emit are the legacy ones. The rules the two
 * adapters share live here, in one place, so they cannot drift:
 *
 * - **the id bridge** — `bridgeId` (`legacyId ?? id`); the bridge id is what
 *   the page navigates, deletes and writes by;
 * - **the D22 tolerance rule** — the `spec*` accessors: a missing or
 *   malformed section degrades to `undefined` instead of failing the whole
 *   list/detail read;
 * - **the shared lookups** — `subjectsById` (badge resolution) and
 *   `staffName` (owner/assignee names).
 */
import type { Product, UserRef } from '../../types';

/** Any row carrying the id bridge (both the `Product` and `Assignment` rows do). */
export interface LegacyRow {
  /** The legacy id the row came from (null when the row has no legacy source). */
  legacyId?: string | null;
  /** The 5-table UUID primary key. */
  id: string;
}

/**
 * The id bridge: the legacy id the page navigates, deletes and writes by.
 * Degrades to the row's own UUID when the row has no legacy source — such a
 * row cannot be addressed on the still-legacy write path, and the pages
 * treat its id as un-navigable.
 */
export function bridgeId(row: LegacyRow): string {
  return row.legacyId ?? row.id;
}

/**
 * The subject rows keyed by their product id — the lookup every adapter's
 * subject badge resolves against (previously rebuilt inline in each).
 */
export function subjectsById(subjectRows: Product[]): Map<string, Product> {
  return new Map(subjectRows.map((s) => [s.id, s]));
}

/**
 * A raw opaque JSON section (`specs` / `details` / `references`) — it may be an
 * object, an array, or absent, and is narrowed via the `spec*` accessors below.
 */
export type SpecSection = unknown;

/** The section as a key/value object, or `undefined` when it is absent or not one. */
function objectSection(specs: SpecSection): Record<string, unknown> | undefined {
  if (specs == null || typeof specs !== 'object' || Array.isArray(specs)) return undefined;
  return specs as Record<string, unknown>;
}

/**
 * The D22 tolerance rule for one section, per expected type: the value is
 * returned only when it actually has that type; an absent section, a missing
 * key, or a wrong type degrades to `undefined` (the caller then falls back to
 * the legacy empty value) instead of throwing.
 */
export function specString(specs: SpecSection, key: string): string | undefined {
  const v = objectSection(specs)?.[key];
  return typeof v === 'string' ? v : undefined;
}

export function specNumber(specs: SpecSection, key: string): number | undefined {
  const v = objectSection(specs)?.[key];
  return typeof v === 'number' ? v : undefined;
}

export function specBoolean(specs: SpecSection, key: string): boolean | undefined {
  const v = objectSection(specs)?.[key];
  return typeof v === 'boolean' ? v : undefined;
}

/**
 * A nested object section. Note `typeof` is the guard (as before), so an
 * array section also counts as "present" — it just has no named keys.
 */
export function specObject(specs: SpecSection, key: string): Record<string, unknown> | undefined {
  const v = objectSection(specs)?.[key];
  return v != null && typeof v === 'object' ? (v as Record<string, unknown>) : undefined;
}

export function specArray(specs: SpecSection, key: string): unknown[] | undefined {
  const v = objectSection(specs)?.[key];
  return Array.isArray(v) ? v : undefined;
}

/**
 * The staff display name for a person id (from the `GET /api/user` staff
 * list); `undefined` for an absent id or an unknown person.
 */
export function staffName(staff: UserRef[], id?: number | null): string | undefined {
  if (id == null) return undefined;
  return staff.find((s) => s.id === id)?.username;
}

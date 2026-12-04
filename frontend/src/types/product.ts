// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.

/**
 * One `product` row of the 5-table model (backend: `dto/product.ProductResponse`,
 * see `docs/DATA_MODEL.md` §4.2) — the consolidated content row (post · occasion ·
 * subject · quiz · question · answer · proof · …), read via `api/products.ts`.
 *
 * Wire notes:
 *   - `id` is a UUID (the 5-table model uses uuid pks — legacy numeric ids are
 *     server-side only).
 *   - `legacyId` is the step 5.3 id bridge: the legacy numeric id the row came from
 *     (null when the row has no legacy source). While the write path still travels the
 *     legacy endpoints, pages navigate, delete and link by this id.
 *   - `kinds` is the list of kind ids; `authors` are person ids (legacy user ids are
 *     reused, so they stay numeric).
 *   - `references` / `specs` are raw per-kind JSON (the governed flesh, e.g. a
 *     post's `{tags, related}`, an occasion's `{start, end, allDay, ...}`); the FE
 *     treats them as opaque until it narrows on the row's kinds.
 */
export interface Product {
  /** UUID primary key. */
  id: string;
  /** The list of kind ids (e.g. `["post"]`, `["occasion"]`, `["quiz", "question"]`). */
  kinds: string[];
  /** Title (null when the row has none — requiredness is per-kind, D17). */
  name?: string | null;
  /** Raw markdown body (null when the row has none). */
  body?: string | null;
  /** Who wrote it — person ids (null when the row stores none). */
  authors?: number[] | null;
  /** The first author's display name, resolved server-side (viewer-aware, the same rule
   *  as the legacy post author name); null when the row has no author or the account
   *  no longer exists. */
  authorName?: string | null;
  /** The product ids this row belongs to (subjects) — null when the row stores none. */
  subjects?: string[] | null;
  /** Raw JSON thing-edges (e.g. media references, linked products). Opaque by design. */
  references?: unknown;
  /** Raw per-kind JSON flesh (the kind's spec). Opaque until narrowed on `kinds`. */
  specs?: unknown;
  /** The legacy id the row came from (the id bridge — today the row's own UUID,
   *  identical to `id`); null when the row has no legacy source. */
  legacyId?: string | null;
  /** Creation time (ISO-8601). */
  created: string;
  /** Last modification time (ISO-8601). */
  updated: string;
}

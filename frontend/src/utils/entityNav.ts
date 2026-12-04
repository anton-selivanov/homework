/**
 * The single owner of "entity kind → app path" for the three linkable
 * domains (post / errand / occasion), plus the deep-link contracts built on
 * top of it:
 *
 *   - `buildReLink(kind, id)`           — the `[Re](...)` reply/pre-fill link;
 *   - `buildNewPostParentUrl(kind, id)` — the `/posts/new?parent=kind:id`
 *     "open the full editor" URL (built by the comments section, parsed by
 *     the New Post page — both must agree, so the builder AND the parser live
 *     here, together);
 *   - `parseNewPostParentParam(params)` — the matching parser for the above.
 *
 * Anything that needs to point at a post / errand / occasion detail route —
 * or pre-fill the editor from one — builds it here, so the route shape lives
 * in exactly one place. (The route *table* itself lives in
 * `components/routes.tsx`; this file is the programmatic builder side.)
 */

/** The three entity kinds that map to a detail route. */
export type EntityKind = 'post' | 'errand' | 'occasion';

const ENTITY_KINDS: readonly EntityKind[] = ['post', 'errand', 'occasion'];

export function isEntityKind(value: string): value is EntityKind {
  return (ENTITY_KINDS as readonly string[]).includes(value);
}

/**
 * The detail route for an entity of the given kind.
 * (An unknown kind — only possible from a widened caller — lands on the
 * post route, matching the previous inline `default:` branches.)
 */
export function entityPath(kind: EntityKind, id: string): string {
  if (kind === 'errand') return `/errands/${id}`;
  if (kind === 'occasion') return `/schedule/occasion?occasionId=${id}`;
  return `/posts/${id}`;
}

/** The `[Re](...)` markdown link used to pre-fill a comment / new post. */
export function buildReLink(kind: EntityKind, id: string): string {
  return `[Re](${entityPath(kind, id)})`;
}

/** The "open the full post editor" deep link for the given parent entity. */
export function buildNewPostParentUrl(kind: EntityKind, id: string): string {
  return `/posts/new?parent=${kind}:${id}`;
}

/** A well-formed `?parent=kind:id` reference parsed out of the query string. */
export interface NewPostParentRef {
  kind: EntityKind;
  id: string;
}

/**
 * Parse the `?parent=kind:id` query param (see `buildNewPostParentUrl`).
 * Returns `null` when the param is absent or malformed — the New Post page
 * treats that as "no parent", exactly as before this builder existed.
 */
export function parseNewPostParentParam(searchParams: URLSearchParams): NewPostParentRef | null {
  const raw = searchParams.get('parent');
  if (!raw) return null;
  const [kind, rawId] = raw.split(':');
  if (!isEntityKind(kind) || !rawId) return null;
  return { kind, id: rawId };
}

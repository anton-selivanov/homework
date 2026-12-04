// Product rows → the legacy page shapes they used to come from (refactor plan step 5.3,
// first page re-point slice — the quiz list). The 5-table read API returns raw rows
// (uuid id + per-kind `specs`/`references`); the pages still render the legacy shapes
// and still navigate/delete by the legacy ids (the write path travels the legacy
// endpoints), so this narrows the raw sections and re-binds the ids through the
// `legacyId` bridge the backend stamps from `product_id_map`.
//
// The narrowing rules the adapters share (the id bridge, the D22-tolerant `spec*`
// section accessors, the subject lookup) live in `rowBridge.ts` — the single home
// for them, so `productMapping` and `assignmentMapping` cannot drift.
//
// Reads are deliberately tolerant (D22 — the same rule as the backend mappers): a
// missing or malformed section degrades to the legacy null/empty value instead of
// failing the whole list.
import type { Occasion, Post, Product, Quiz, Subject } from '../../types';
import { excerptOf } from '../search';
import {
  bridgeId,
  specArray,
  specBoolean,
  specNumber,
  specString,
  subjectsById,
} from './rowBridge';

/**
 * Quiz rows (`kinds` containing `"quiz"`) → the quiz list's `Quiz` shape:
 * `title` ← `name`, `questionCount` ← `references.members` (the mirror writes
 * `{members: [{id, order}]}`), the subject badge ← `subjects[0]` resolved against the
 * subject rows, and `id`/`subjectId` ← the `legacyId` bridge (a row without a legacy
 * source degrades to `0` — it cannot be navigated or deleted while writes are legacy).
 * @param quizRows the `?kind=quiz` product rows.
 * @param subjectRows the `?kind=subject` product rows the badges resolve against.
 */
export function toQuizzes(quizRows: Product[], subjectRows: Product[]): Quiz[] {
  const byId = subjectsById(subjectRows);
  return quizRows.map((row) => {
    const subjectId = row.subjects?.[0];
    const subject = subjectId ? byId.get(subjectId) : undefined;
    return {
      id: bridgeId(row),
      title: row.name ?? '',
      subjectId: subject?.legacyId ?? subject?.id ?? '',
      subjectName: subject?.name ?? '',
      questionCount: memberCount(row),
    };
  });
}

/**
 * Subject rows (`kinds` containing `"subject"`) → the list pages' `Subject` badge shape:
 * `name` ← `name`, the color/order/parent ← the subject's `specs`
 * (`{color, order, parent}`), `id` ← the `legacyId` bridge (rows without a legacy
 * source are dropped — they cannot be matched by the pages' legacy-id lookups).
 * @param subjectRows the `?kind=subject` product rows.
 */
export function toSubjects(subjectRows: Product[]): Subject[] {
  return subjectRows.flatMap((row) => {
    if (row.legacyId == null && row.id == null) return [];
    return [
      {
        id: bridgeId(row),
        name: row.name ?? '',
        color: specString(row.specs, 'color'),
        orderNumber: specNumber(row.specs, 'order'),
        parent: specBoolean(row.specs, 'parent'),
      },
    ];
  });
}

/** The length of `references.members` (0 when the section is missing or malformed). */
function memberCount(row: Product): number {
  return specArray(row.references, 'members')?.length ?? 0;
}

// ---------------------------------------------------------------------------
// The home-feed re-point (step 5.3, slice 2): the posts page's `kind=post` rows
// → the `Post` shape the card renders. The payloads the raw row lacks — the
// errand-report marker, the comment's parent, the excerpt — come from the row's
// own `body` (the legacy server flags were derived from those same markers), and
// the ids / author name come from the row's `legacyId` bridge and its server-
// resolved `authorName`.
// ---------------------------------------------------------------------------

/** The feed's visibility toggles (hidden by default, parity with the legacy feed). */
export interface ToPostsOptions {
  /** Whether to keep the errand auto-report posts (dropped by default). */
  includeErrandReports?: boolean;
  /** Whether to keep the comment posts (dropped by default). */
  includeComments?: boolean;
}

/** The target a leading `[Re](...)` link points at (null when the body is no comment). */
type ReTarget = { kind: 'post' | 'errand' | 'occasion'; id: string };

const RE_POST = /^\s*\[Re\]\(\/posts\/([\w-]+)\)/;
const RE_ERRAND = /^\s*\[Re\]\(\/errands\/([\w-]+)\)/;
const RE_OCCASION = /^\s*\[Re\]\(\/schedule\/occasion\?occasionId=([\w-]+)\)/;

/**
 * The target a leading comment link points at, or null when the body is no
 * comment. Mirrors the backend `ReGrammar` (same anchor — a `[Re](...)` link at
 * the very start of the body, optional leading whitespace — and same order).
 */
function reTargetOf(body: string): ReTarget | null {
  let m = body.match(RE_POST);
  if (m) return { kind: 'post', id: m[1] };
  m = body.match(RE_ERRAND);
  if (m) return { kind: 'errand', id: m[1] };
  m = body.match(RE_OCCASION);
  if (m) return { kind: 'occasion', id: m[1] };
  return null;
}

/**
 * Post rows (`kinds` containing `"post"`) → the feed's `Post` shape: `title` ←
 * `name`, `content` ← `body`, `id`/`subjectId` ← the `legacyId` bridge (a row
 * without a legacy source degrades to `0` — it cannot be navigated or deleted
 * while writes are legacy), `authorName` ← the server-resolved name, `excerpt` ←
 * the shared `excerptOf`, and the report/comment flags ← the body's markers.
 * Report and comment rows are dropped unless the toggles say otherwise (parity
 * with the legacy feed's `includeErrandReports` / `includeComments` server flags,
 * now applied client-side so the pages keep working while reads travel the
 * product API).
 * @param postRows the `?kind=post` product rows.
 * @param subjectRows the `?kind=subject` product rows the badges resolve against.
 * @param opts the feed's visibility toggles (defaults: both hidden).
 */
export function toPosts(
  postRows: Product[],
  subjectRows: Product[],
  opts: ToPostsOptions = {},
): Post[] {
  const { includeErrandReports = false, includeComments = false } = opts;
  const byId = new Map<string, Product>(subjectRows.map((s) => [s.id, s]));
  const out: Post[] = [];
  for (const row of postRows) {
    const body = typeof row.body === 'string' ? row.body : '';
    // The report marker (the same invisible `<!-- errand-report:N -->` the legacy
    // server derived `isErrandReport` from).
    const isErrandReport = body.trimStart().startsWith('<!-- errand-report:');
    if (isErrandReport && !includeErrandReports) continue;
    const reTarget = reTargetOf(body);
    if (reTarget && !includeComments) continue;
    const subjectId = row.subjects?.[0];
    const subject = subjectId ? byId.get(subjectId) : undefined;
    out.push({
      id: bridgeId(row),
      title: row.name ?? '',
      content: body,
      subjectId: subject?.legacyId ?? subject?.id,
      subjectName: subject?.name ?? '',
      authorId: row.authors?.[0],
      authorName: row.authorName ?? undefined,
      excerpt: excerptOf(body),
      createdAt: row.created,
      updatedAt: row.updated ?? undefined,
      isErrandReport,
      isComment: reTarget != null,
      commentParentKind: reTarget?.kind,
      commentParentId: reTarget?.id,
    });
  }
  return out;
}

// ---------------------------------------------------------------------------
// The calendar re-point (step 5.3, slice 3): the Schedule page's `kind=occasion`
// rows → the `Occasion` shape the grid and the month/year views render. The
// time window + color/location live in the row's `specs` (the mirror's
// `OccasionSpec`), the description is the row's `body` (the legacy wire's
// `description` is the base post's content), and the ids re-bind through the
// `legacyId` bridge — so the grids, the `occasionToTimeEvents` expansion and the
// month counts all run unchanged on the legacy shape.

/**
 * One occasion product row → the `Occasion` shape the page renders, resolving the
 * subject badge against the given subject rows: `title` ← `name`, `description` ←
 * `body`, the window/location/color ← the occasion's `specs`
 * (`{start, end, allDay, color, location}`), `id`/`subjectId` ← the `legacyId`
 * bridge (a row without a legacy source degrades to `0` — it cannot be navigated
 * while writes are legacy), and the timestamps ← `created`/`updated`.
 *
 * Reads are deliberately tolerant (D22 — the same rule as the other adapters):
 * a missing or malformed `specs` section degrades to the legacy empty values
 * (`''` dates — `occasionToTimeEvents` then yields no events for the row, the
 * legacy no-window behaviour) instead of failing the read.
 */
function occasionFor(row: Product, bySubjectId: Map<string, Product>): Occasion {
  const subject =
    Array.isArray(row.subjects) && row.subjects.length > 0
      ? bySubjectId.get(row.subjects[0])
      : undefined;
  return {
    id: bridgeId(row),
    title: row.name ?? '',
    description: typeof row.body === 'string' ? row.body : '',
    location: specString(row.specs, 'location') ?? '',
    startAt: specString(row.specs, 'start') ?? '',
    endAt: specString(row.specs, 'end') ?? '',
    color: specString(row.specs, 'color'),
    subjectId: subject?.legacyId ?? subject?.id,
    createdAt: row.created,
    updatedAt: row.updated ?? row.created,
  };
}

/**
 * A single occasion row → the `Occasion` shape the detail/edit pages render
 * (step 5.3, slice 4 — the by-legacy-id read comes back as one row, not a page).
 * @param row the `kind=occasion` product row.
 * @param subjectRows the `?kind=subject` product rows the subject badge resolves
 *   against (empty/omitted → `subjectId` degrades to `undefined`).
 */
export function toOccasion(row: Product, subjectRows: Product[] = []): Occasion {
  return occasionFor(row, subjectsById(subjectRows));
}

/**
 * Occasion rows (`kinds` containing `"occasion"`) → the schedule's `Occasion`
 * shape (one `toOccasion` per row, sharing the subject lookup).
 * @param occasionRows the `?kind=occasion` product rows.
 * @param subjectRows the `?kind=subject` product rows the subject badge resolves against.
 */
export function toOccasions(occasionRows: Product[], subjectRows: Product[]): Occasion[] {
  const bySubjectId = subjectsById(subjectRows);
  return occasionRows.map((row) => occasionFor(row, bySubjectId));
}

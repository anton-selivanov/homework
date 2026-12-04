/**
 * Single source of truth for role / permission logic.
 *
 * Role hierarchy (highest → lowest): ADMIN > EDITOR > READER.
 * All callers (session, AuthGate, PostsList, RequireRole, Schedule, etc.)
 * should import from here instead of defining their own comparisons.
 */
import type { Role, User, Errand } from '../types';

/** Numeric rank for each role (higher = more privileges). */
const ROLE_RANK: Record<Role, number> = {
  READER: 0,
  EDITOR: 1,
  ADMIN: 2,
};

/**
 * Normalize a user's role.
 * Unauthenticated / guest (id === 0) users are always READER.
 */
export function getNormalizedRole(user: User | null): Role {
  if (!user || user.id === 0) return 'READER';
  const r = (user.role || '').toUpperCase();
  if (r === 'ADMIN') return 'ADMIN';
  if (r === 'EDITOR') return 'EDITOR';
  return 'READER';
}

/** True when the role allows creating / editing content. */
export function canEdit(role: Role | null): boolean {
  return role === 'ADMIN' || role === 'EDITOR';
}

/**
 * True when `userRole` meets or exceeds `required` in the hierarchy.
 * e.g. ADMIN passes both ADMIN and EDITOR gates; EDITOR passes EDITOR and READER.
 */
export function hasRole(userRole: Role | null, required: Role): boolean {
  if (!userRole) return false;
  return ROLE_RANK[userRole] >= ROLE_RANK[required];
}

/**
 * True when `user` is the assignee of an errand (any kind) but NOT its owner.
 *
 * Such a user gets a *sealed* errand: they can still do the work — tick off a
 * checklist (SIMPLE), take / retake the quiz (QUIZ), or log a completion (HABIT) —
 * but they cannot edit the errand, its checklist, its quiz, or delete it (that
 * would let them alter — or dodge — the very thing they are being asked to do).
 * The owner (who created it) and everyone else keep full edit rights — with the
 * exception that an ADMIN is a full editor on <em>every</em> errand: an ADMIN
 * who is the assignee (and not the owner) is still not sealed, so they can
 * edit/delete any errand or quiz regardless of author or assignee.
 *
 * This mirrors the backend `security/ErrandSeal` policy: the server enforces it
 * (403 on the mutating endpoints), this drives the client UI (hiding the edit
 * affordances). It is intentionally per-errand (assignee vs. owner), not a
 * global role — the same staff account is a full editor on its own errands but
 * sealed on the ones asked of it.
 */
export function isSealedErrandAssignee(
  errand: Errand | null | undefined,
  user: User | null,
): boolean {
  if (!errand || !user) return false;
  if (getNormalizedRole(user) === 'ADMIN') return false;
  const isAssignee = errand.assigneeId != null && errand.assigneeId === user.id;
  const isOwner = errand.ownerId != null && errand.ownerId === user.id;
  return isAssignee && !isOwner;
}

/**
 * True when `user` is the owner of `errand` (and not a sealed assignee of it),
 * so they may toggle the "what the assignee sees" preview to check it over
 * before handing it off.
 *
 * The owner is always a non-sealed user (see {@link isSealedErrandAssignee}), so
 * this reduces to: the owner, but not when they are *also* the assignee — a
 * self-assigned errand has no separate assignee viewpoint to preview. Mirrors
 * the detail page's `canPreviewSealed` so the rule is testable in one place.
 */
export function canPreviewSealedErrand(
  errand: Errand | null | undefined,
  user: User | null,
): boolean {
  if (!errand || !user) return false;
  const isOwner = errand.ownerId != null && errand.ownerId === user.id;
  const isAssignee = errand.assigneeId != null && errand.assigneeId === user.id;
  return isOwner && !isAssignee;
}

/**
 * True when `user` may soft-archive/unarchive `errand`: the owner, or an ADMIN.
 *
 * A sealed assignee (or any non-owner staff) is NOT granted archive rights — that
 * would let them hide the very work they are asked to do. This mirrors the backend
 * `ErrandService.assertCanArchive` (owner or ADMIN only), so the server stays the
 * source of truth; this only drives the client UI (showing the Archive button).
 */
export function canArchiveErrand(errand: Errand | null | undefined, user: User | null): boolean {
  if (!errand || !user) return false;
  if (getNormalizedRole(user) === 'ADMIN') return true;
  return errand.ownerId != null && errand.ownerId === user.id;
}

/**
 * Pure comment-threading logic for the comments section.
 *
 * A "comment" is a `Post` with `commentParentId` / `commentParentKind` set.
 * A "reply" is a comment whose `commentParentId` points to another comment
 * (not the original parent entity). Top-level comments have `commentParentId`
 * null or equal to the parent entity's id.
 *
 * React-free so the threading rules can be unit-tested without a render tree.
 */
import type { Post } from '../types';

/** A flat comment list grouped into top-level threads and per-parent replies. */
export interface CommentThread {
  /** Top-level comments (direct children of the parent entity). */
  topLevel: Post[];
  /** Replies grouped by the id of the comment they reply to. Sorted by `createdAt` ascending. */
  repliesByParent: Map<string, Post[]>;
}

/**
 * Group a flat comment list into a thread structure.
 *
 * Top-level: comments whose `commentParentId` is null or equals `parentId`.
 * Replies: everything else, grouped by the `commentParentId` they point to.
 * Replies within each group are sorted by `createdAt` ascending.
 */
export function groupComments(comments: Post[], parentId: string): CommentThread {
  const topLevel: Post[] = [];
  const repliesByParent = new Map<string, Post[]>();

  for (const c of comments) {
    const isTop = c.commentParentId == null || c.commentParentId === parentId;
    if (isTop) {
      topLevel.push(c);
    } else if (c.commentParentId != null) {
      const arr = repliesByParent.get(c.commentParentId) ?? [];
      arr.push(c);
      repliesByParent.set(c.commentParentId, arr);
    }
  }

  for (const arr of repliesByParent.values()) {
    arr.sort((a, b) => (a.createdAt ?? '').localeCompare(b.createdAt ?? ''));
  }

  return { topLevel, repliesByParent };
}

/**
 * Count all descendants of a comment (its replies + their replies, recursively).
 */
export function countDescendants(id: string, repliesByParent: Map<string, Post[]>): number {
  const children = repliesByParent.get(id) ?? [];
  let total = children.length;
  for (const child of children) {
    total += countDescendants(child.id, repliesByParent);
  }
  return total;
}

/**
 * Strip the leading `[Re](...)` parent link from comment content.
 *
 * Comments start with `[Re](/posts/123)` — the link is rendered separately in
 * the comment header, so the body render removes it.
 */
export function stripReLink(content: string): string {
  return content.replace(/^\s*\[Re\]\([^)]*\)\s*/, '');
}

/**
 * Extract the `[Re](...)` link target (the URL in parentheses) from comment
 * content. Returns `''` when the link is absent.
 */
export function extractReLinkTarget(content: string): string {
  return content.match(/^\s*\[Re\]\(([^)]*)\)/)?.[1] ?? '';
}

/**
 * Thread-connector color palette, cycled in pre-order across every branch that
 * has replies. Lived in the component as a render-time counter before this was
 * extracted; it is structural (not a view concern) so the assignment order is
 * computed once here and can be unit-tested.
 */
export const THREAD_LINE_PALETTE = [
  '#3b82f6',
  '#8b5cf6',
  '#ec4899',
  '#f59e0b',
  '#10b981',
  '#06b6d4',
  '#ef4444',
  '#6366f1',
];

/**
 * Assign each comment branch that has ≥1 reply a connector color, in pre-order
 * depth-first visitation (top-level comments in list order, then each one's
 * reply subtree, then the next sibling). Returns a map from the branch's
 * comment id to the color of the container holding its replies.
 *
 * This is the pure equivalent of the `nextColor()` counter the component
 * previously ran during render: identical ordering, but stateless + testable.
 */
export function assignBranchColors(
  thread: CommentThread,
  palette: readonly string[] = THREAD_LINE_PALETTE,
): Map<string, string> {
  const colors = new Map<string, string>();
  let next = 0;
  const visit = (id: string): void => {
    const children = thread.repliesByParent.get(id) ?? [];
    if (children.length === 0) return;
    colors.set(id, palette[next % palette.length]);
    next += 1;
    for (const child of children) visit(child.id);
  };
  for (const top of thread.topLevel) visit(top.id);
  return colors;
}

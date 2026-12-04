import { describe, it, expect } from 'vitest';
import {
  groupComments,
  countDescendants,
  stripReLink,
  extractReLinkTarget,
  assignBranchColors,
  THREAD_LINE_PALETTE,
} from './commentThreads';
import type { Post } from '../types';

/** Build a minimal Post for threading tests. */
function makeComment(overrides: Partial<Post> & { id: string }): Post {
  return {
    title: `Comment ${overrides.id}`,
    content: `body ${overrides.id}`,
    createdAt: '2025-01-01T00:00:00Z',
    ...overrides,
  };
}

describe('groupComments', () => {
  it('classifies a comment with no parent as top-level', () => {
    const c = makeComment({ id: '1', commentParentId: undefined });
    const { topLevel, repliesByParent } = groupComments([c], '99');
    expect(topLevel).toEqual([c]);
    expect(repliesByParent.size).toBe(0);
  });

  it('classifies a comment whose parent is the entity as top-level', () => {
    const c = makeComment({ id: '1', commentParentId: '99' });
    const { topLevel } = groupComments([c], '99');
    expect(topLevel).toEqual([c]);
  });

  it('classifies a comment whose parent is another comment as a reply', () => {
    const c = makeComment({ id: '1', commentParentId: '50' });
    const { topLevel, repliesByParent } = groupComments([c], '99');
    expect(topLevel).toHaveLength(0);
    expect(repliesByParent.get('50')).toEqual([c]);
  });

  it('groups multiple replies under the same parent and sorts by createdAt', () => {
    const a = makeComment({ id: '1', commentParentId: '50', createdAt: '2025-03-01T00:00:00Z' });
    const b = makeComment({ id: '2', commentParentId: '50', createdAt: '2025-01-01T00:00:00Z' });
    const c = makeComment({ id: '3', commentParentId: '50', createdAt: '2025-02-01T00:00:00Z' });
    const { repliesByParent } = groupComments([a, b, c], '99');
    expect(repliesByParent.get('50')).toEqual([b, c, a]);
  });

  it('returns empty structure for an empty list', () => {
    const { topLevel, repliesByParent } = groupComments([], '99');
    expect(topLevel).toEqual([]);
    expect(repliesByParent.size).toBe(0);
  });

  it('ignores comments with a null commentParentId that are not the entity', () => {
    // commentParentId is null (not the entity) → treated as top-level
    const c = makeComment({ id: '1', commentParentId: undefined });
    const { topLevel } = groupComments([c], '99');
    expect(topLevel).toHaveLength(1);
  });
});

describe('countDescendants', () => {
  it('returns 0 when there are no replies', () => {
    const map = new Map<string, Post[]>();
    expect(countDescendants('1', map)).toBe(0);
  });

  it('counts direct replies', () => {
    const r1 = makeComment({ id: '10' });
    const r2 = makeComment({ id: '11' });
    const map = new Map([['1', [r1, r2]]]);
    expect(countDescendants('1', map)).toBe(2);
  });

  it('counts nested replies recursively', () => {
    const r1 = makeComment({ id: '10' });
    const r2 = makeComment({ id: '11' });
    const r3 = makeComment({ id: '12' });
    const r4 = makeComment({ id: '13' });
    const map = new Map([
      ['1', [r1]],
      ['10', [r2, r3]],
      ['12', [r4]],
    ]);
    // 1 → r1 → r2, r3 → r4
    expect(countDescendants('1', map)).toBe(1 + 2 + 1);
  });
});

describe('stripReLink', () => {
  it('removes the leading [Re](...) link', () => {
    expect(stripReLink('[Re](/posts/123)\n\nHello')).toBe('Hello');
  });

  it('handles leading whitespace before the link', () => {
    expect(stripReLink('  [Re](/posts/45)\nBody')).toBe('Body');
  });

  it('returns content unchanged when there is no link', () => {
    expect(stripReLink('Just a comment')).toBe('Just a comment');
  });

  it('does not strip a [Re](...) link that is not at the start', () => {
    expect(stripReLink('Hello\n\n[Re](/posts/99)')).toBe('Hello\n\n[Re](/posts/99)');
  });
});

describe('extractReLinkTarget', () => {
  it('extracts the URL target', () => {
    expect(extractReLinkTarget('[Re](/posts/123)\n\nBody')).toBe('/posts/123');
  });

  it('extracts an occasion-style target', () => {
    expect(extractReLinkTarget('[Re](/schedule/occasion?occasionId=4)\nBody')).toBe(
      '/schedule/occasion?occasionId=4',
    );
  });

  it('returns empty string when there is no link', () => {
    expect(extractReLinkTarget('Just a comment')).toBe('');
  });
});

describe('assignBranchColors', () => {
  it('assigns no colors when there are no replies', () => {
    const c1 = makeComment({ id: '1', commentParentId: undefined });
    const c2 = makeComment({ id: '2', commentParentId: undefined });
    const thread = groupComments([c1, c2], '99');
    expect(assignBranchColors(thread).size).toBe(0);
  });

  it('assigns one color per branch that has replies, in pre-order', () => {
    // top1 (2 replies)  ─┐
    // top2 (1 reply r2a │ pre-order: 1, then 2, then 21
    //         └ r2a (1 reply r2a1) ┘
    const top1 = makeComment({ id: '1' });
    const r1a = makeComment({ id: '11', commentParentId: '1' });
    const r1b = makeComment({ id: '12', commentParentId: '1' });
    const top2 = makeComment({ id: '2' });
    const r2a = makeComment({ id: '21', commentParentId: '2' });
    const r2a1 = makeComment({ id: '211', commentParentId: '21' });
    const thread = groupComments([top1, top2, r1a, r1b, r2a, r2a1], '99');
    const colors = assignBranchColors(thread);
    expect([...colors.entries()]).toEqual([
      ['1', THREAD_LINE_PALETTE[0]],
      ['2', THREAD_LINE_PALETTE[1]],
      ['21', THREAD_LINE_PALETTE[2]],
    ]);
    // Leaves (no children) get no color.
    expect(colors.has('11')).toBe(false);
    expect(colors.has('211')).toBe(false);
  });

  it('cycles the palette when there are more branches than colors', () => {
    // 10 top-level comments each with 1 reply → 10 branches; palette has 8.
    const comments: Post[] = [];
    for (let i = 1; i <= 10; i += 1) {
      comments.push(makeComment({ id: String(i), commentParentId: undefined }));
      comments.push(makeComment({ id: String(100 + i), commentParentId: String(i) }));
    }
    const thread = groupComments(comments, '99');
    const colors = assignBranchColors(thread);
    expect(colors.get('1')).toBe(THREAD_LINE_PALETTE[0]); // branch index 0
    expect(colors.get('2')).toBe(THREAD_LINE_PALETTE[1]); // branch index 1
    expect(colors.get('9')).toBe(THREAD_LINE_PALETTE[0]); // branch index 8 → 8 % 8
    expect(colors.get('10')).toBe(THREAD_LINE_PALETTE[1]); // branch index 9 → 9 % 8
  });
});

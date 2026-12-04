/**
 * Unit tests for the entity-kind → app-path builders (`entityNav.ts`).
 *
 * These lock down the route shapes and the `?parent=kind:id` deep-link
 * contract (builder + parser must round-trip), so the three domains can't
 * drift apart again.
 */
import { describe, it, expect } from 'vitest';
import {
  entityPath,
  buildReLink,
  buildNewPostParentUrl,
  parseNewPostParentParam,
  isEntityKind,
} from './entityNav';

describe('entityPath', () => {
  it('maps each kind to its detail route', () => {
    expect(entityPath('post', '42')).toBe('/posts/42');
    expect(entityPath('errand', '7')).toBe('/errands/7');
    expect(entityPath('occasion', '3')).toBe('/schedule/occasion?occasionId=3');
  });
});

describe('buildReLink', () => {
  it('wraps the entity path in a [Re](...) markdown link', () => {
    expect(buildReLink('post', '42')).toBe('[Re](/posts/42)');
    expect(buildReLink('errand', '7')).toBe('[Re](/errands/7)');
    expect(buildReLink('occasion', '3')).toBe('[Re](/schedule/occasion?occasionId=3)');
  });
});

describe('buildNewPostParentUrl / parseNewPostParentParam (round-trip)', () => {
  it.each(['post', 'errand', 'occasion'] as const)('round-trips kind=%s', (kind) => {
    const url = buildNewPostParentUrl(kind, '9');
    const query = url.split('?')[1];
    const parsed = parseNewPostParentParam(new URLSearchParams(query));
    expect(parsed).toEqual({ kind, id: '9' });
  });
});

describe('parseNewPostParentParam', () => {
  it('returns null when the param is absent', () => {
    expect(parseNewPostParentParam(new URLSearchParams('habitErrand=5'))).toBeNull();
  });

  it('returns null for malformed values', () => {
    expect(parseNewPostParentParam(new URLSearchParams('parent=post'))).toBeNull();
    expect(parseNewPostParentParam(new URLSearchParams('parent=post:'))).toBeNull();
    expect(parseNewPostParentParam(new URLSearchParams('parent=banana:3'))).toBeNull();
  });
});

describe('isEntityKind', () => {
  it('accepts the three known kinds and rejects the rest', () => {
    expect(isEntityKind('post')).toBe(true);
    expect(isEntityKind('errand')).toBe(true);
    expect(isEntityKind('occasion')).toBe(true);
    expect(isEntityKind('quiz')).toBe(false);
    expect(isEntityKind('')).toBe(false);
  });
});

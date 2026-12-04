import { describe, it, expect } from 'vitest';
import { getEditableText } from './postText';
import type { Post } from '../types';

function makePost(overrides: Partial<Post>): Post {
  return {
    id: '1',
    title: 't',
    content: 'raw md',
    subjectName: 's',
    authorName: 'a',
    createdAt: '2026-01-01T00:00:00Z',
    ...overrides,
  };
}

describe('getEditableText', () => {
  it("returns the post's content", () => {
    expect(getEditableText(makePost({ content: 'raw md' }))).toBe('raw md');
  });

  it('returns empty string when content is empty', () => {
    expect(getEditableText(makePost({ content: '' }))).toBe('');
  });
});

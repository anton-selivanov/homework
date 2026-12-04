import { describe, it, expect } from 'vitest';
import { stripHtmlComments } from './stripHtmlComments';

describe('stripHtmlComments', () => {
  it('removes a single HTML comment', () => {
    expect(stripHtmlComments('hello <!-- note --> world')).toBe('hello  world');
  });

  it('removes multiple comments', () => {
    expect(stripHtmlComments('a <!-- 1 --> b <!-- 2 --> c')).toBe('a  b  c');
  });

  it('removes a comment that spans multiple lines', () => {
    expect(stripHtmlComments('x\n<!-- line1\nline2 -->\ny')).toBe('x\n\ny');
  });

  it('removes the errand-report machine marker', () => {
    expect(stripHtmlComments('<!-- errand-report:17 -->Done')).toBe('Done');
  });

  it('leaves content without comments unchanged', () => {
    expect(stripHtmlComments('# Title\n\nbody text')).toBe('# Title\n\nbody text');
  });

  it('leaves an unclosed comment (no closing -->) alone', () => {
    expect(stripHtmlComments('text <!-- not closed')).toBe('text <!-- not closed');
  });
});

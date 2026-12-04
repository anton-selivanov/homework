import { describe, it, expect } from 'vitest';
import { parseMediaRefs } from './mediaRef';

describe('parseMediaRefs', () => {
  it('finds one reference with alt, url, index and length', () => {
    expect(parseMediaRefs('hi ![cat](/u/cat.png) there')).toEqual([
      { alt: 'cat', url: '/u/cat.png', index: 3, length: 18 },
    ]);
  });

  it('finds multiple references in source order', () => {
    const refs = parseMediaRefs('![a](/u/a.png) ![b](/u/b.png)');
    expect(refs).toHaveLength(2);
    expect(refs.map((r) => r.url)).toEqual(['/u/a.png', '/u/b.png']);
    expect(refs[1].index).toBeGreaterThan(refs[0].index + refs[0].length - 1);
  });

  it('returns [] when there is no content or no image reference', () => {
    expect(parseMediaRefs('')).toEqual([]);
    expect(parseMediaRefs('no media here')).toEqual([]);
  });

  it('ignores plain markdown links (no leading !)', () => {
    expect(parseMediaRefs('[text](/u/a.png)')).toEqual([]);
  });
});

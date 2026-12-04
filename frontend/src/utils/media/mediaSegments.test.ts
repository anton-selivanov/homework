import { describe, it, expect } from 'vitest';
import { parseMediaSegments, hasMediaSegment, inlineBlobMedia } from './mediaSegments';

describe('parseMediaSegments', () => {
  it('splits text and media in order', () => {
    const segments = parseMediaSegments('hi ![cat](/u/cat.png) there');
    expect(segments).toEqual([
      { kind: 'text', text: 'hi ' },
      { kind: 'media', alt: 'cat', url: '/u/cat.png' },
      { kind: 'text', text: ' there' },
    ]);
  });

  it('returns [] for empty content', () => {
    expect(parseMediaSegments('')).toEqual([]);
  });

  it('handles text-only content', () => {
    expect(parseMediaSegments('no media here')).toEqual([{ kind: 'text', text: 'no media here' }]);
  });
});

describe('hasMediaSegment', () => {
  it('is true when a media segment exists', () => {
    expect(hasMediaSegment(parseMediaSegments('![a](/u/a.png)'))).toBe(true);
  });

  it('is false for text-only content', () => {
    expect(hasMediaSegment(parseMediaSegments('just text'))).toBe(false);
  });
});

describe('inlineBlobMedia', () => {
  it("wraps a standalone blob url as markdown using the matching media's alt", () => {
    const out = inlineBlobMedia('pre blob:https://host/uuid1 post', [
      { alt: 'pic', url: 'blob:https://host/uuid1' },
    ]);
    expect(out).toBe('pre ![pic](blob:https://host/uuid1) post');
  });

  it('matches each blob url to its own media item, not by position', () => {
    // Media listed in a different order than the blob urls appear in the content.
    const out = inlineBlobMedia('a blob:https://host/A b blob:https://host/B', [
      { alt: 'second', url: 'blob:https://host/B' },
      { alt: 'first', url: 'blob:https://host/A' },
    ]);
    expect(out).toBe('a ![first](blob:https://host/A) b ![second](blob:https://host/B)');
  });

  it('leaves an unrecognized blob url untouched (does not delete it)', () => {
    const out = inlineBlobMedia('x blob:https://host/unknown y', [
      { alt: 'pic', url: 'blob:https://host/known' },
    ]);
    expect(out).toBe('x blob:https://host/unknown y');
  });

  it('leaves a well-formed ![alt](blob) reference untouched (no double-wrapping)', () => {
    // Regression: the renderer previously wrapped the blob URL that was ALREADY
    // the reference's URL, producing `![a](![a](blob:…))` — a malformed segment
    // the media renderer then classified as a plain file link.
    const ref = '![program.pdf](blob:http://localhost:5173/abc-1)';
    const out = inlineBlobMedia(ref, [
      { alt: 'program.pdf', url: 'blob:http://localhost:5173/abc-1' },
    ]);
    expect(out).toBe(ref);
  });

  it('leaves a plain [text](blob) link untouched', () => {
    const ref = '[program](blob:http://localhost:5173/abc-1)';
    const out = inlineBlobMedia(ref, [
      { alt: 'program.pdf', url: 'blob:http://localhost:5173/abc-1' },
    ]);
    expect(out).toBe(ref);
  });

  it('wraps a standalone blob next to an already-formed reference of the same url', () => {
    const out = inlineBlobMedia('see ![a](blob:http://h/A) and blob:http://h/B here', [
      { alt: 'a', url: 'blob:http://h/A' },
      { alt: 'b', url: 'blob:http://h/B' },
    ]);
    expect(out).toBe('see ![a](blob:http://h/A) and ![b](blob:http://h/B) here');
  });

  it('is a no-op when there is no media array', () => {
    expect(inlineBlobMedia('blob:https://x/y', [])).toBe('blob:https://x/y');
  });

  it('is a no-op when there is no content', () => {
    expect(inlineBlobMedia('', [{ alt: 'a', url: '/u/a.png' }])).toBe('');
  });
});

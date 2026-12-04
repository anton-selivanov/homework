import { describe, it, expect } from 'vitest';
import {
  removeMediaFromContent,
  updateAltInContent,
  insertMediaAtPosition,
  replaceMediaUrl,
  rewriteMediaReferences,
} from './mediaContent';
import type { PendingMedia } from '../../types';

describe('removeMediaFromContent', () => {
  it('removes a markdown image reference', () => {
    const input = 'before ![cat](/uploads/images/cat.png) after';
    // Note: the reference itself is removed verbatim; surrounding whitespace
    // is preserved (only the result is trimmed at both ends).
    expect(removeMediaFromContent(input, '/uploads/images/cat.png')).toBe('before  after');
  });

  it('removes a text-link reference too', () => {
    expect(removeMediaFromContent('a [doc](/u/file.pdf) b', '/u/file.pdf')).toBe('a  b');
  });

  it('removes every occurrence of the same reference', () => {
    const input = 'a ![x](/u/one.png) b ![y](/u/one.png) c';
    const out = removeMediaFromContent(input, '/u/one.png');
    expect(out).not.toContain('one.png');
    expect(out).toMatch(/a.*b.*c/);
  });

  it('leaves unrelated text intact', () => {
    const input = 'hello ![keep](/u/other.png) world';
    expect(removeMediaFromContent(input, '/u/one.png')).toBe(input);
  });

  it('returns trimmed output', () => {
    expect(removeMediaFromContent('  ![x](/u/a.png)  ', '/u/a.png')).toBe('');
  });
});

describe('updateAltInContent', () => {
  it('replaces the alt text of a matching image reference', () => {
    const input = 'intro ![old alt](/u/img.png) outro';
    expect(updateAltInContent(input, '/u/img.png', 'new alt')).toBe(
      'intro ![new alt](/u/img.png) outro',
    );
  });

  it('does not touch non-matching URLs', () => {
    const input = '![old](/u/other.png)';
    expect(updateAltInContent(input, '/u/img.png', 'new')).toBe(input);
  });
});

describe('insertMediaAtPosition', () => {
  it('inserts at an empty document', () => {
    expect(insertMediaAtPosition('', 0, '/u/a.png', 'alt')).toBe('![alt](/u/a.png)\n');
  });

  it('inserts on its own line when mid-sentence', () => {
    expect(insertMediaAtPosition('hello world', 5, '/u/a.png', 'alt')).toBe(
      'hello\n![alt](/u/a.png)\n world',
    );
  });

  it("defaults the alt text to 'media'", () => {
    expect(insertMediaAtPosition('', 0, '/u/a.png', '')).toBe('![media](/u/a.png)\n');
  });
});

describe('replaceMediaUrl', () => {
  it('rewrites the URL of an image reference, preserving the alt text', () => {
    expect(replaceMediaUrl('see ![program.pdf](blob:x)', 'blob:x', '/uploads/p.pdf')).toBe(
      'see ![program.pdf](/uploads/p.pdf)',
    );
  });

  it('rewrites plain link references too', () => {
    expect(replaceMediaUrl('[file](pic.png)', 'pic.png', '/uploads/pic.png')).toBe(
      '[file](/uploads/pic.png)',
    );
  });

  it('does not touch alt text that mentions the old URL', () => {
    expect(replaceMediaUrl('![pic.png](/other/url.png)', 'pic.png', '/uploads/pic.png')).toBe(
      '![pic.png](/other/url.png)',
    );
  });

  it('rewrites bare blob URLs outside references', () => {
    expect(replaceMediaUrl('check blob:x and ![a](blob:x)', 'blob:x', '/u/a')).toBe(
      'check /u/a and ![a](/u/a)',
    );
  });

  it('is a no-op when urls match or oldUrl is empty', () => {
    expect(replaceMediaUrl('x blob:x', 'blob:x', 'blob:x')).toBe('x blob:x');
    expect(replaceMediaUrl('x', '', '/u/a')).toBe('x');
  });
});

// ---------------------------------------------------------------------------
// rewriteMediaReferences (pure content rewrite after upload)
// ---------------------------------------------------------------------------

/** Build a minimal pending media item for tests. */
function makePending(partial: Partial<PendingMedia> = {}): PendingMedia {
  const file = new File(['x'], partial.file?.name ?? 'pic.png', { type: 'image/png' });
  return {
    file,
    preview: partial.preview ?? 'blob:preview',
    altText: partial.altText ?? '',
    serverUrl: partial.serverUrl ?? null,
  };
}

describe('rewriteMediaReferences', () => {
  it('replaces blob preview and filename references with the server URL', () => {
    const med = makePending({ altText: 'cat', serverUrl: '/uploads/cat.png' });
    const content = 'before ![cat](blob:preview) and [cat](pic.png) after';
    const result = rewriteMediaReferences(content, [med]);
    expect(result).toContain('![cat](/uploads/cat.png)');
    expect(result).toContain('[cat](/uploads/cat.png)');
    expect(result).not.toContain('blob:preview');
    expect(result).not.toContain('pic.png');
  });

  it('rewrites a default-alt (filename) blob reference without corrupting the alt text', () => {
    // Regression: the default alt text IS the filename, and the reference is
    // inserted with the blob URL. The old substring swap matched the filename
    // inside the alt, moved the server URL into the alt, and left the blob URL
    // in place (so the ref was pruned as dangling and the media "disappeared").
    const med = makePending({
      altText: 'program.pdf',
      serverUrl: '/uploads/images/abc-123.pdf',
      preview: 'blob:http://localhost:5173/xyz-1',
    });
    const content = 'Notes\n![program.pdf](blob:http://localhost:5173/xyz-1)';
    const result = rewriteMediaReferences(content, [med]);
    expect(result).toContain('![program.pdf](/uploads/images/abc-123.pdf)');
    expect(result).not.toContain('blob:');
    // The URL must not have leaked into the alt text (the old corruption).
    expect(result).not.toContain('![/uploads/');
    // Exactly one media reference — no double-append.
    expect(result.split('/uploads/images/abc-123.pdf').length - 1).toBe(1);
  });

  it('appends media that is not referenced anywhere in the content', () => {
    const med = makePending({ altText: 'dog', serverUrl: '/uploads/dog.png' });
    const result = rewriteMediaReferences('some text', [med]);
    expect(result).toContain('![dog](/uploads/dog.png)');
  });

  it('does not double-append when the media is already referenced', () => {
    const med = makePending({ altText: 'cat', serverUrl: '/uploads/cat.png' });
    const result = rewriteMediaReferences('![cat](/uploads/cat.png)', [med]);
    expect(result.split('/uploads/cat.png').length - 1).toBe(1);
  });

  it('throws when an uploaded item has no serverUrl (partial upload)', () => {
    const med = makePending({ altText: 'x' }); // serverUrl defaults to null
    expect(() => rewriteMediaReferences('content', [med])).toThrow(/failed to upload/i);
  });
});

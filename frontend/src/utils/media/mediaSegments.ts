/**
 * Pure parsing helpers for markdown content that embeds media.
 *
 * These functions are side-effect free and fully unit-testable. They are used
 * by `MarkdownMediaRenderer` (and could be reused elsewhere) to split raw
 * markdown into ordered text / media segments.
 *
 * The `![alt](url` shape itself is defined once in `mediaRef.ts`
 * (`parseMediaRefs`); this module tokenizes with it. Contrast with
 * `mediaContent.ts`: that module handles **mutation** of the markdown string
 * (insert, remove, replace, alt text).
 */

import { parseMediaRefs } from './mediaRef';

// Regex pattern to match a standalone blob URL (preview / upload data URL)
const BLOB_URL_REGEX = /blob:https?:\/\/[^\s)]+/g;

/** A single media reference parsed out of markdown. */
export interface ParsedMedia {
  alt: string;
  url: string;
}

/** A parsed segment: either a text fragment or an inline media item. */
export type MediaSegment = { kind: 'text'; text: string } | ({ kind: 'media' } & ParsedMedia);

/**
 * Split `content` into an ordered array of text and media segments.
 *
 * `![alt](url)` occurrences become `{ kind: 'media', alt, url }` segments;
 * everything in between becomes `{ kind: 'text', text }` segments.
 *
 * @example
 * parseMediaSegments("hi ![cat](/uploads/images/cat.png) there")
 * // => [ { kind: 'text', text: 'hi ' },
 * //      { kind: 'media', alt: 'cat', url: '/uploads/images/cat.png' },
 * //      { kind: 'text', text: ' there' } ]
 */
export function parseMediaSegments(content: string): MediaSegment[] {
  if (!content) return [];

  const segments: MediaSegment[] = [];
  let cursor = 0;
  for (const ref of parseMediaRefs(content)) {
    if (ref.index > cursor) {
      segments.push({ kind: 'text', text: content.slice(cursor, ref.index) });
    }
    segments.push({ kind: 'media', alt: ref.alt, url: ref.url });
    cursor = ref.index + ref.length;
  }

  if (cursor < content.length) {
    segments.push({ kind: 'text', text: content.slice(cursor) });
  }

  return segments;
}

/** True when `segments` contains at least one media item. */
export function hasMediaSegment(segments: MediaSegment[]): boolean {
  return segments.some((s) => s.kind === 'media');
}

/**
 * Wrap standalone blob URLs found in `content` as `![alt](url)` markdown.
 *
 * Each blob URL in the content is matched to the `media` entry whose `url`
 * equals it (the renderer passes each item's `preview` blob URL as `url`), so
 * the mapping is exact and independent of ordering. A blob URL with no matching
 * media item is left as-is — we never delete text we can't confidently map.
 *
 * A blob URL that is already the URL part of a markdown reference
 * (`![alt](url)` / `[text](url)` — i.e. preceded by `(`) is left untouched:
 * wrapping it again would nest it (`![a](![a](blob:…))`) and the renderer
 * would then misclassify the malformed segment as a plain file link.
 *
 * Pure and side-effect free, so the mapping rule is easy to unit-test.
 */
export function inlineBlobMedia(content: string, media: ParsedMedia[]): string {
  if (!content) return content;
  if (media.length === 0) return content;
  if (!BLOB_URL_REGEX.test(content)) return content;

  const byUrl = new Map<string, ParsedMedia>();
  for (const med of media) byUrl.set(med.url, med);

  BLOB_URL_REGEX.lastIndex = 0;
  return content.replace(BLOB_URL_REGEX, (blobUrl, offset: number) => {
    // Already the URL part of a reference: `![alt](` / `[text](` precedes it.
    if (content[offset - 1] === '(') return blobUrl;
    const med = byUrl.get(blobUrl);
    return med ? `![${med.alt || ''}](${med.url})` : blobUrl;
  });
}

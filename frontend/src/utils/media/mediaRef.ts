/**
 * Single definition of the markdown image-reference shape: `![alt](url)`.
 *
 * The renderer (`mediaSegments.parseMediaSegments`) and the alt-text mutator
 * (`mediaContent.updateAltInContent`) both build on `parseMediaRefs`, so the
 * shape of an image reference is defined in exactly one place.
 *
 * Note: `mediaContent.removeMediaFromContent` intentionally keeps its own
 * regexes — it removes a media URL across *several* reference shapes (image,
 * plain link, bare URL) with base/filename fuzzy matching, which is a distinct
 * concern from enumerating the image shape.
 *
 * Pure and unit-testable (see `mediaRef.test.ts`).
 */

/** One `![alt](url` image reference and its position in the source. */
export interface MediaRef {
  alt: string;
  url: string;
  /** Start index (inclusive) of the full `![alt](url` match. */
  index: number;
  /** Length (code units) of the full match. */
  length: number;
}

// Shared grammar: `![alt](url)`. `\s*` allows an optional space before `(` —
// a superset of the historical parse rule and consistent with the alt-mutation
// rule, so consolidating onto it is strictly more permissive. `[^)]+` stops
// the url at the first `)`.
const MEDIA_REF_RE = /!\[([^\]]*)\]\s*\(([^)]+)\)/g;

/**
 * Find every `![alt](url` image reference in `content`, in source order, each
 * carrying its `alt`, `url`, start `index`, and `length`.
 */
export function parseMediaRefs(content: string): MediaRef[] {
  const refs: MediaRef[] = [];
  MEDIA_REF_RE.lastIndex = 0;
  let match: RegExpExecArray | null;
  while ((match = MEDIA_REF_RE.exec(content)) !== null) {
    refs.push({
      alt: match[1],
      url: match[2],
      index: match.index,
      length: match[0].length,
    });
  }
  return refs;
}

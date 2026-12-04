/**
 * Pure utility functions for manipulating markdown content that references
 * media (images/videos). These are independent of React and easily testable.
 */

import { parseMediaRefs } from './mediaRef';
import type { PendingMedia } from '../../types';
import { failedMediaError } from '../errors';

/** Escape special regex characters in a string. */
function escapeRegex(str: string): string {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/**
 * Remove all markdown references to a given media URL from content.
 * Handles:
 *   - ![alt](url)      (markdown image)
 *   - [text](url)      (markdown link without ! prefix)
 *   - [text](baseUrl?) (link with query params)
 *   - [text](filename) (bare filename reference)
 *   - bare URL in text
 */
export function removeMediaFromContent(content: string, mediaUrl: string): string {
  const url = escapeRegex(mediaUrl);
  // A reference's target may appear as the exact URL, its base (query stripped),
  // or its bare filename — each possibly followed by more (e.g. `?query`).
  // One pattern covers all three for both images and links.
  const base = escapeRegex(mediaUrl.split('?')[0]);
  const filename = escapeRegex(mediaUrl.split('/').pop() || mediaUrl);
  const reference = new RegExp(
    `!?\\[[^\\]]*\\]\\s*\\((?:${url}|${base}[^)]*|${filename}[^)]*)\\)`,
    'g',
  );
  const withoutReferences = content.replace(reference, '');
  // Then any bare (unbracketed) occurrences of the exact URL.
  return withoutReferences.replace(new RegExp(url, 'g'), '').trim();
}

/**
 * Update the alt text in a markdown image reference ![oldAlt](url) → ![newAlt](url).
 * Built on `parseMediaRefs` so the `![alt](url` shape is shared with the parser.
 */
export function updateAltInContent(content: string, mediaUrl: string, newAltText: string): string {
  let result = '';
  let cursor = 0;
  for (const ref of parseMediaRefs(content)) {
    if (ref.url === mediaUrl) {
      result += content.slice(cursor, ref.index) + `![${newAltText}](${ref.url})`;
      cursor = ref.index + ref.length;
    }
  }
  result += content.slice(cursor);
  return result;
}

/**
 * Insert a markdown media reference at a given cursor position.
 * Ensures the insertion is on its own line.
 */
export function insertMediaAtPosition(
  content: string,
  position: number,
  mediaUrl: string,
  altText: string,
): string {
  const markdownMedia = `![${altText || 'media'}](${mediaUrl})`;
  const before = content.substring(0, position);
  const after = content.substring(position);

  if (before.length > 0 && !before.endsWith('\n')) {
    return before + '\n' + markdownMedia + '\n' + after;
  }
  return before + markdownMedia + '\n' + after;
}

/**
 * Replace media references that point at `oldUrl` with `newUrl` — markdown-aware.
 *
 * Unlike a naive substring swap, this only rewrites
 * the **URL position** of a media reference — `![alt](oldUrl)` and
 * `[text](oldUrl)` — so the alt/text is never touched. This matters because
 * the default alt text is the file name: a substring swap of the file name
 * would corrupt `![program.pdf](blob:…)` (moving the new URL into the alt)
 * instead of fixing the reference's URL.
 *
 * Bare (non-reference) occurrences of `oldUrl` are rewritten only for `blob:`
 * URLs, which are opaque strings that can never appear as meaningful text.
 */
export function replaceMediaUrl(content: string, oldUrl: string, newUrl: string): string {
  if (!oldUrl || oldUrl === newUrl) return content;
  const refPattern = new RegExp(`(!?\\[[^\\]]*\\]\\s*\\()${escapeRegex(oldUrl)}\\)`, 'g');
  let result = content.replace(
    refPattern,
    (_match: string, prefix: string) => `${prefix}${newUrl})`,
  );
  if (oldUrl.startsWith('blob:')) {
    result = result.split(oldUrl).join(newUrl);
  }
  return result;
}

/**
 * Rewrite content so every uploaded media reference points at its canonical
 * server URL, and append any media that wasn't referenced in the text.
 *
 * Pure (no React) so it is unit-testable. Throws if any uploaded item ended
 * up with no `serverUrl` — a partial upload is a real failure the caller must
 * surface to the user rather than silently dropping media.
 */
export function rewriteMediaReferences(content: string, uploaded: PendingMedia[]): string {
  let newContent = content;

  const failed = uploaded.filter((med) => !med.serverUrl);
  if (failed.length > 0) {
    throw failedMediaError(failed.map((m) => m.file.name));
  }

  for (const med of uploaded) {
    const realUrl = med.serverUrl;
    if (!realUrl) continue;

    // Rewrite every reference (blob preview or filename) to the real URL.
    // Markdown-aware: only the reference's URL position is touched, never the
    // alt text (the default alt is the filename, so a naive substring swap
    // would corrupt the reference instead of fixing it).
    for (const urlToReplace of [med.preview, med.file.name]) {
      if (urlToReplace && newContent.includes(urlToReplace)) {
        newContent = replaceMediaUrl(newContent, urlToReplace, realUrl);
      }
    }

    // If the media item wasn't referenced in content at all, append it.
    if (!newContent.includes(realUrl)) {
      newContent = newContent + `\n![${med.altText || 'media'}](${realUrl})\n`;
    }
  }

  return newContent;
}

/**
 * Drag-and-drop contract between `MediaPanel` (drag source) and
 * `MarkdownEditor` (drop target).
 *
 * Previously these DataTransfer MIME keys were magic strings repeated in both
 * components. They live here so the "source writes what the target reads"
 * guarantee is enforced in a single, documented place.
 *
 *   - `text/uri-list`  — the media URL (primary)
 *   - `text/plain`     — the media URL (fallback; some browsers only expose this)
 *   - `application/x-alt-text` — the media alt text
 *
 * Pure helper (no React) — lives in `utils/` alongside the other pure modules.
 */

export const DRAG_DATA_MEDIA_URL = 'text/uri-list';
export const DRAG_DATA_MEDIA_URL_FALLBACK = 'text/plain';
export const DRAG_DATA_ALT_TEXT = 'application/x-alt-text';

/** Paint the data-transfer payload a dragged media item will expose. */
export function setMediaDragData(
  dataTransfer: DataTransfer,
  mediaUrl: string,
  altText: string,
): void {
  dataTransfer.setData(DRAG_DATA_MEDIA_URL, mediaUrl);
  dataTransfer.setData(DRAG_DATA_MEDIA_URL_FALLBACK, mediaUrl);
  dataTransfer.setData(DRAG_DATA_ALT_TEXT, altText || '');
  dataTransfer.effectAllowed = 'copy';
}

/** Read back a dropped media payload (URL + optional alt text). */
export function readMediaDragData(dataTransfer: DataTransfer): {
  mediaUrl: string;
  altText: string;
} {
  const mediaUrl =
    dataTransfer.getData(DRAG_DATA_MEDIA_URL) || dataTransfer.getData(DRAG_DATA_MEDIA_URL_FALLBACK);
  const altText = dataTransfer.getData(DRAG_DATA_ALT_TEXT) || '';
  return { mediaUrl, altText };
}

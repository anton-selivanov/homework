/**
 * Pure helpers for post media URLs and markdown. No React state — safe to use
 * anywhere (components, hooks, api adapters).
 */

/**
 * Normalize a media URL for display and comparison.
 *
 * - `blob:` object URLs (local previews) are returned unchanged.
 * - Absolute `http(s)://…` URLs are returned unchanged.
 * - Already-normalized `/uploads/media/…` (and legacy `/uploads/images/…`)
 *   paths are returned unchanged.
 * - Bare filenames (e.g. `photo.jpg`) or other relative paths are rewritten
 *   to the canonical `/uploads/media/<filename>` shape.
 *
 * This is the single source of truth for "give me a displayable media URL" —
 * callers should not re-implement the `blob:` / `http` / `/uploads` checks.
 */
const CANONICAL_MEDIA_PREFIXES = ['/uploads/media/', '/uploads/images/'];

export function normalizeUrl(url: string): string {
  if (!url) return url;
  if (url.startsWith('blob:')) return url;
  if (url.startsWith('http://') || url.startsWith('https://')) return url;
  if (CANONICAL_MEDIA_PREFIXES.some((prefix) => url.startsWith(prefix))) return url;
  const filename = url.split('/').pop() || url;
  return `/uploads/media/${filename}`;
}

const IMAGE_EXT_RE = /\.(jpe?g|png|webp|gif|svg)$/i;
const VIDEO_EXT_RE = /\.(mp4|webm|ogg|ogv|mov|mkv)$/i;
// Audio extensions (mirrors the backend whitelist). `.ogg` is deliberately left
// out: it is already covered by the video list above, and a `<video>` element
// plays Ogg audio fine — so a file is never classified as both audio and video.
const AUDIO_EXT_RE = /\.(mp3|wav|m4a|flac|aac)$/i;
const PDF_EXT_RE = /\.pdf(\?|$)/i;

/**
 * Detect a YouTube URL.
 */
export function isYoutubeUrl(url: string): boolean {
  try {
    const urlObj = new URL(url);
    const hostname = urlObj.hostname.toLowerCase();
    return hostname.includes('youtube.com') || hostname.includes('youtu.be');
  } catch {
    return false;
  }
}

/**
 * Extract a single embeddable YouTube **video** ID from a URL, or `null` when
 * the URL does not point at one video (channel, playlist, malformed, …).
 *
 * Handles the common shapes: `youtube.com/watch?v=ID`, `youtube.com/shorts/ID`,
 * and `youtu.be/ID`.
 *
 * Single source of truth for "is this an embeddable YouTube video" — used by
 * `YouTubeRenderer` (the 16:9 embed) and `SmartLink` (which turns a
 * `[text](youtube…)` link into that same embed instead of a dead link).
 */
export function getYouTubeVideoId(url: string): string | null {
  try {
    const urlObj = new URL(url);
    // Hostname matching is case-insensitive, but the path — and therefore the
    // video ID it contains — is NOT lowercased: YouTube IDs are case-sensitive.
    const hostname = urlObj.hostname.toLowerCase();
    const pathname = urlObj.pathname;

    if (hostname.includes('youtube.com')) {
      // /shorts/VIDEO_ID (the /shorts/ prefix is matched case-insensitively;
      // the captured ID keeps its original case).
      const shorts = pathname.match(/^\/shorts\/(.+)$/i);
      if (shorts && shorts[1]) return shorts[1];
      // /watch?v=VIDEO_ID
      const v = urlObj.searchParams.get('v');
      if (v) return v;
      return null;
    }
    // youtu.be/VIDEO_ID
    if (hostname.includes('youtu.be')) {
      const id = pathname.split('/').filter(Boolean).pop();
      if (id) return id;
    }
    return null;
  } catch {
    return null;
  }
}

/**
 * Detect an image by its URL extension.
 */
export function isImageUrl(url: string): boolean {
  return IMAGE_EXT_RE.test(url);
}

/**
 * Detect a video by its URL extension. Single source of truth for the
 * "is this media a video?" check (previously duplicated inline in
 * `MarkdownMediaRenderer` and `MediaPanel`).
 */
export function isVideoUrl(url: string): boolean {
  return VIDEO_EXT_RE.test(url);
}

/**
 * Detect audio by its URL extension. Single source of truth for the "is this
 * media audio?" check. `.ogg` is intentionally excluded (see `AUDIO_EXT_RE`) so
 * it stays with {@link isVideoUrl} and is never double-classified.
 */
export function isAudioUrl(url: string): boolean {
  return AUDIO_EXT_RE.test(url);
}

/**
 * Detect a PDF by its URL extension (query-string aware).
 *
 * An embedded `![alt](url)` PDF renders as an inline, viewable document; the
 * plain `[alt](url)` link form renders as a download/open link. Server URLs are
 * classified by this extension check; pending `blob:` previews by MIME type.
 */
export function isPdfUrl(url: string): boolean {
  return PDF_EXT_RE.test(url);
}

/**
 * Classify a media URL by extension into a rendering kind.
 * - `'youtube'` — should render as a YouTube embed (youtube.com or youtu.be URLs)
 * - `'video'` — should render as `<video>`
 * - `'audio'` — should render as `<audio>`
 * - `'image'` — should render as `<img>`
 * - `'file'`  — should render as a file link (pdf, doc, zip, …)
 *
 * `blob:` URLs (no extension) always classify as `'file'`; callers that
 * know the MIME type should use {@link getKindFromMime} instead.
 */
export function getMediaKind(url: string): 'image' | 'video' | 'audio' | 'file' | 'youtube' {
  if (isYoutubeUrl(url)) return 'youtube';
  if (isVideoUrl(url)) return 'video';
  if (isAudioUrl(url)) return 'audio';
  if (isImageUrl(url)) return 'image';
  return 'file';
}

/**
 * Determine the rendering kind from a MIME type string (e.g. `File.type`).
 * Useful for pending media where the URL is a `blob:` URL with no extension.
 */
export function getKindFromMime(mime: string): 'image' | 'video' | 'audio' | 'file' {
  if (mime.startsWith('video/')) return 'video';
  if (mime.startsWith('audio/')) return 'audio';
  if (mime.startsWith('image/')) return 'image';
  return 'file';
}

/**
 * Derive a human-readable label for a media file.
 * Prefers `alt` (the user's alt text) when non-empty; otherwise falls back
 * to the filename portion of the URL (stripping query params).
 */
export function getFileLabel(url: string, alt?: string): string {
  if (alt && alt.trim()) return alt.trim();
  const cleanUrl = url.split('?')[0];
  const filename = cleanUrl.split('/').pop() || 'file';
  return filename;
}

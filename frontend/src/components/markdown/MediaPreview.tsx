/**
 * Renders the *visual* for one media item: image, video, YouTube, PDF, or file.
 *
 * This is the single source of the "media → element" mapping, shared by the two
 * surfaces that display media:
 *   - `variant="inline"` — the read path (posts, errand reports): media sized for
 *     reading, PDFs open in the browser's inline viewer, files are download links,
 *     videos are muted + looping previews.
 *   - `variant="tile"`   — the editor's management grid: square tiles, PDFs show as
 *     a tile, and images/files are drag sources (when `draggable` is set).
 *
 * Styling stays with each surface: callers pass their own CSS `classes`
 * (see {@link MediaPreviewClasses}), so this component owns the *structure*
 * (which element, its attributes, the shared file glyph) without imposing one
 * visual design on both. The file icon lives here once, so it can't drift
 * between the two surfaces.
 */
import type { DragEvent, KeyboardEvent, MouseEvent, ReactNode } from 'react';
import YouTubeRenderer from './YouTubeRenderer';
import IconButton from '../ui/IconButton';
import { getFileLabel } from '../../utils/media/mediaUrl';
import { setMediaDragData } from '../../utils/media/mediaDrag';

/** The rendering kind of a media item. `'pdf'` is a sub-case of `'file'` that the
 *  read path presents inline; the editor grid presents it as an ordinary tile. */
export type MediaKind = 'youtube' | 'video' | 'audio' | 'image' | 'pdf' | 'file';

/** Which surface is presenting the media (drives structure, not styling). */
export type MediaVariant = 'inline' | 'tile';

/** Per-surface CSS classes. Every member is optional — an omitted class simply
 *  renders that element unstyled-inherited (e.g. the editor grid styles its
 *  `<img>` via the parent tile, so it passes no `image` class). */
export interface MediaPreviewClasses {
  /** Class for the `<img>` element. */
  image?: string;
  /** Extra class for a clickable `<img>` (e.g. "click to enlarge" — cursor cue). */
  imageClickable?: string;
  /** Class for the `<video>` element. */
  video?: string;
  /** Class for the `<audio>` element. */
  audio?: string;
  /** Class wrapping the {@link YouTubeRenderer} (editor grid only). */
  youtubeWrap?: string;
  /** Class for the PDF `<iframe>` (read path only). */
  pdf?: string;
  /** Class wrapping the inline PDF `<iframe>` — a positioning box that also
   *  hosts the ⤢ expand button (read path, lightbox only). */
  pdfWrap?: string;
  /** Class for the PDF ⤢ expand button that opens the full-screen reader. */
  pdfExpand?: string;
  /** Class for the file wrapper (`<a download>` in the read path, a `<div>` tile in the grid). */
  file?: string;
  /** Class for the file icon `<span>`. */
  fileIcon?: string;
  /** Class for the file name `<span>`. */
  fileName?: string;
}

interface MediaPreviewProps {
  /** Displayable media URL (already normalized by the caller). */
  src: string;
  /** Resolved kind (the caller decides `'pdf'` vs `'file'`). */
  kind: MediaKind;
  /** Alt text / accessible label; used as the `<img>` alt and file label. */
  alt?: string;
  /** Which surface is presenting the media. */
  variant: MediaVariant;
  /** The surface's CSS classes (see {@link MediaPreviewClasses}). */
  classes?: MediaPreviewClasses;
  /** When set (editor grid), the image / file tile becomes a drag source. */
  draggable?: { url: string; alt: string };
  /** When set, the image doubles as a "click to enlarge" button (lightbox hook). */
  onImageClick?: () => void;
  /** When set, the inline PDF gains a ⤢ expand button that opens it full-screen
   *  (the lightbox hook). The inline viewer stays usable alongside it. */
  onPdfClick?: () => void;
  /** File-icon size in px (read path uses 16, the editor grid uses 24). */
  iconSize?: number;
  /** File-icon stroke width (read path uses 2, the editor grid uses 1.5). */
  iconStrokeWidth?: number;
}

/** The shared "document" glyph, defined once for every surface. */
function FileGlyph({ size = 16, strokeWidth = 2 }: { size?: number; strokeWidth?: number }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth={strokeWidth}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
      <polyline points="14 2 14 8 20 8" />
    </svg>
  );
}

/**
 * Render a single media item for the given surface.
 *
 * The structure per `(variant, kind)` is:
 *   - youtube → `<YouTubeRenderer>` (bare inline, wrapped in a box in the grid)
 *   - video   → `<video controls>` (muted + looping inline)
 *   - audio   → `<audio controls>` (both surfaces)
 *   - image   → `<img>`
 *   - pdf     → inline: `<iframe>` (browser PDF viewer); grid: a file tile
 *   - file    → inline: `<a download>`; grid: a (draggable) file tile
 */
export default function MediaPreview({
  src,
  kind,
  alt,
  variant,
  classes = {},
  draggable,
  onImageClick,
  onPdfClick,
  iconSize = 16,
  iconStrokeWidth = 2,
}: MediaPreviewProps): ReactNode {
  const onDragStart = draggable
    ? (e: DragEvent<HTMLElement>) => setMediaDragData(e.dataTransfer, draggable.url, draggable.alt)
    : undefined;
  const dragProps = onDragStart ? { draggable: true, onDragStart } : {};

  if (kind === 'youtube') {
    return classes.youtubeWrap ? (
      <div className={classes.youtubeWrap}>
        <YouTubeRenderer url={src} />
      </div>
    ) : (
      <YouTubeRenderer url={src} />
    );
  }

  if (kind === 'video') {
    return (
      <video
        src={src}
        controls
        className={classes.video}
        preload="metadata"
        muted={variant === 'inline'}
        loop={variant === 'inline'}
      />
    );
  }

  if (kind === 'audio') {
    return <audio src={src} controls className={classes.audio} preload="metadata" />;
  }

  if (kind === 'image') {
    // Optional "click to enlarge" hook (the post lightbox). When set the
    // single `<img>` doubles as a keyboard-reachable button (role + tabIndex +
    // Enter/Space); the click is kept from bubbling to any tap-to-open card.
    if (onImageClick) {
      const label = `${alt || 'image'} — click to enlarge`;
      return (
        <img
          src={src}
          alt={alt || 'media'}
          className={[classes.image, classes.imageClickable].filter(Boolean).join(' ') || undefined}
          title="Click to enlarge"
          role="button"
          aria-label={label}
          tabIndex={0}
          loading="lazy"
          decoding="async"
          onClick={(e: MouseEvent<HTMLImageElement>) => {
            e.stopPropagation();
            onImageClick();
          }}
          onKeyDown={(e: KeyboardEvent<HTMLImageElement>) => {
            if (e.key === 'Enter' || e.key === ' ') {
              e.preventDefault();
              e.stopPropagation();
              onImageClick();
            }
          }}
        />
      );
    }
    return (
      <img
        src={src}
        alt={alt || 'media'}
        className={classes.image}
        loading="lazy"
        decoding="async"
        {...dragProps}
      />
    );
  }

  // PDFs render inline only in the read path; the editor grid shows them as a tile.
  if (kind === 'pdf' && variant === 'inline') {
    // No expand hook: just the inline viewer (structure unchanged).
    if (!onPdfClick) {
      return <iframe src={src} title={alt || 'PDF document'} className={classes.pdf} />;
    }
    // Lightbox hook: the inline viewer stays, plus a ⤢ button (top-right) that
    // opens it full-screen. The button is a sibling of the iframe — not the
    // iframe itself — so it never fights the native PDF viewer's own controls,
    // and a click on it is a real <button> (so a tap-to-open card ignores it).
    const label = `${alt || 'PDF document'} — open full-screen reader`;
    return (
      <div className={classes.pdfWrap}>
        <iframe src={src} title={alt || 'PDF document'} className={classes.pdf} />
        <span className={classes.pdfExpand} onClick={(e) => e.stopPropagation()}>
          <IconButton
            icon={<span aria-hidden="true">⤢</span>}
            label={label}
            onClick={() => onPdfClick()}
          />
        </span>
      </div>
    );
  }

  // File (and grid-variant PDF): the shared glyph + a human label.
  const icon = (
    <span className={classes.fileIcon}>
      <FileGlyph size={iconSize} strokeWidth={iconStrokeWidth} />
    </span>
  );
  const name = <span className={classes.fileName}>{getFileLabel(src, alt)}</span>;

  if (variant === 'inline') {
    return (
      <a href={src} download target="_blank" rel="noopener noreferrer" className={classes.file}>
        {icon}
        {name}
      </a>
    );
  }

  return (
    <div className={classes.file} {...dragProps}>
      {icon}
      {name}
    </div>
  );
}

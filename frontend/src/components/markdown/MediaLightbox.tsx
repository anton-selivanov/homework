/**
 * Full-screen media presentation ("lightbox") for the viewable media of a
 * rendered content body (a post, an errand description, …): inline images and
 * inline PDFs. The read path's clickable `<img>` (see `MediaPreview`
 * `onImageClick`) or the inline PDF's ⤢ expand button (`onPdfClick`) opens
 * it; the arrows step through the body's media in the order they appear in
 * the content.
 *
 * Presentation + interaction only: the caller owns *which* items exist and
 * *which* one is current (`items` + `index`) — `MarkdownMediaRenderer`
 * computes both from the markdown segments and renders this at the end.
 *
 * An image is presented as an `<img>`; a PDF is presented as an `<iframe>`
 * using the browser's native viewer (zoom / scroll / select / download).
 *
 * Behaviour:
 *   - Escape closes (returns to the post); ArrowLeft / ArrowRight navigate,
 *     wrapping around at the ends.
 *   - The controls (arrows, close, caption) fade out after the mouse is idle
 *     and reappear on the next mouse move — a quiet stage until the user looks.
 *   - Backdrop click or the ✕ button closes.
 *   - Body scroll is locked while open; focus moves to the close button.
 *
 * Dialog chrome (own buttons, `role="dialog"` + `aria-modal`) follows the
 * `ui/ConfirmDialog` idiom.
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import styles from './MediaLightbox.module.css';

/** One viewable item of the lightbox collection (already displayable). */
export interface LightboxItem {
  src: string;
  alt?: string;
  /** How to present the item on the stage. */
  kind: 'image' | 'pdf';
}

interface MediaLightboxProps {
  /** The ordered viewable media (images + PDFs) of the content body. */
  items: LightboxItem[];
  /** The index into `items` to present now. */
  index: number;
  /** Present another item (the caller keeps the index state). */
  onNavigate: (index: number) => void;
  /** Close the lightbox (backdrop click, ✕, or Escape). */
  onClose: () => void;
}

/** How long after the last mouse move the controls stay visible. */
const HIDE_DELAY_MS = 1500;

export default function MediaLightbox({ items, index, onNavigate, onClose }: MediaLightboxProps) {
  const count = items.length;
  const current = items[index];

  const prev = useCallback(
    () => onNavigate((index - 1 + count) % count),
    [index, count, onNavigate],
  );
  const next = useCallback(() => onNavigate((index + 1) % count), [index, count, onNavigate]);

  const closeRef = useRef<HTMLButtonElement>(null);
  const hideTimer = useRef<number | undefined>(undefined);
  // Controls start visible so the first view is not empty (a keyboard or
  // assistive-tech open should never start on a bare image).
  const [controlsVisible, setControlsVisible] = useState(true);

  // Close on Escape; ArrowLeft / ArrowRight navigate (mirrors the on-screen
  // arrows). Registered once per navigation step, like ConfirmDialog's.
  useEffect(() => {
    const handler = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
      else if (e.key === 'ArrowLeft') prev();
      else if (e.key === 'ArrowRight') next();
    };
    window.addEventListener('keydown', handler);
    return () => window.removeEventListener('keydown', handler);
  }, [onClose, prev, next]);

  // Focus the close button on open and lock body scroll while presented.
  useEffect(() => {
    closeRef.current?.focus();
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.body.style.overflow = prevOverflow;
      window.clearTimeout(hideTimer.current);
    };
  }, []);

  /** Reveal the controls; hide them again after the mouse has been idle. */
  const showControls = () => {
    setControlsVisible(true);
    window.clearTimeout(hideTimer.current);
    hideTimer.current = window.setTimeout(() => setControlsVisible(false), HIDE_DELAY_MS);
  };

  if (!current) return null;

  const chromeVisible = controlsVisible ? ` ${styles.controlsVisible}` : '';

  // Portal to <body>: the overlay is `position: fixed`, and any ancestor with
  // a `transform` (e.g. PostCard's `.clickable:active` tap affordance) would
  // otherwise become its containing block and yank it off-screen mid-click —
  // which is also what made the in-overlay buttons unclickable from a card.
  return createPortal(
    <div
      className={styles.overlay + chromeVisible}
      onMouseMove={showControls}
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-label={`Media ${index + 1} of ${count}`}
    >
      {current.kind === 'pdf' ? (
        <iframe
          className={styles.pdf}
          src={current.src}
          title={current.alt || 'PDF document'}
          onClick={(e) => e.stopPropagation()}
        />
      ) : (
        <img
          className={styles.image}
          src={current.src}
          alt={current.alt || 'enlarged media'}
          draggable={false}
          onClick={(e) => e.stopPropagation()}
        />
      )}

      {count > 1 && (
        <>
          <button
            type="button"
            className={styles.arrowPrev}
            aria-label="Previous media"
            title="Previous (←)"
            onClick={(e) => {
              e.stopPropagation();
              prev();
            }}
          >
            <svg
              width="26"
              height="26"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2.5"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <polyline points="15 18 9 12 15 6" />
            </svg>
          </button>
          <button
            type="button"
            className={styles.arrowNext}
            aria-label="Next media"
            title="Next (→)"
            onClick={(e) => {
              e.stopPropagation();
              next();
            }}
          >
            <svg
              width="26"
              height="26"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2.5"
              strokeLinecap="round"
              strokeLinejoin="round"
              aria-hidden="true"
            >
              <polyline points="9 18 15 12 9 6" />
            </svg>
          </button>
        </>
      )}

      <button
        ref={closeRef}
        type="button"
        className={styles.closeBtn}
        aria-label="Close viewer"
        title="Close (Esc)"
        onClick={(e) => {
          e.stopPropagation();
          onClose();
        }}
      >
        <svg
          width="20"
          height="20"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2.5"
          strokeLinecap="round"
          strokeLinejoin="round"
          aria-hidden="true"
        >
          <line x1="18" y1="6" x2="6" y2="18" />
          <line x1="6" y1="6" x2="18" y2="18" />
        </svg>
      </button>

      <div className={styles.caption} onClick={(e) => e.stopPropagation()}>
        {current.alt ? <span className={styles.alt}>{current.alt}</span> : null}
        <span className={styles.counter}>
          {index + 1} / {count}
        </span>
      </div>
    </div>,
    document.body,
  );
}

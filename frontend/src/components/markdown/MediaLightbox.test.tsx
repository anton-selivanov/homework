// @vitest-environment happy-dom
/**
 * MediaLightbox presents the viewable item (image or PDF) at `index` and
 * reports navigation / close to the caller (which owns the index state). We
 * assert the wiring:
 *   - an image item is presented as an <img>, a PDF item as an <iframe>,
 *   - arrow buttons + ArrowLeft/ArrowRight step (wrapping at the ends),
 *     across images and PDFs in content order,
 *   - Escape / ✕ / backdrop close,
 *   - a single-item body hides the arrows (only ✕ remains).
 */
import { describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import MediaLightbox, { type LightboxItem } from './MediaLightbox';

const items: LightboxItem[] = [
  { src: '/uploads/media/a.png', alt: 'first', kind: 'image' },
  { src: '/uploads/media/report.pdf', alt: 'report', kind: 'pdf' },
  { src: '/uploads/media/b.png', alt: 'second', kind: 'image' },
];

function renderLightbox(overrides: Partial<React.ComponentProps<typeof MediaLightbox>> = {}) {
  const onNavigate = vi.fn();
  const onClose = vi.fn();
  const utils = render(
    <MediaLightbox
      items={items}
      index={0}
      onNavigate={onNavigate}
      onClose={onClose}
      {...overrides}
    />,
  );
  return { onNavigate, onClose, ...utils };
}

describe('MediaLightbox', () => {
  it('presents an image item as an <img> at the current index', () => {
    cleanup();
    renderLightbox({ index: 2 });
    // The overlay is portaled to <body>, so query the document.
    const img = document.querySelector('img');
    expect(img?.getAttribute('src')).toBe('/uploads/media/b.png');
    expect(img?.getAttribute('alt')).toBe('second');
  });

  it('presents a PDF item as an <iframe> (the browser viewer)', () => {
    cleanup();
    renderLightbox({ index: 1 });
    const frame = document.querySelector('iframe');
    expect(frame).toBeTruthy();
    expect(frame?.getAttribute('src')).toBe('/uploads/media/report.pdf');
    // A PDF is not rendered as an <img>.
    expect(document.querySelector('img')).toBeNull();
  });

  it('navigates between an image and a PDF with the arrows, in content order', () => {
    cleanup();
    const first = renderLightbox({ index: 0 });
    fireEvent.click(screen.getByRole('button', { name: 'Next media' }));
    expect(first.onNavigate).toHaveBeenLastCalledWith(1); // the PDF
    first.unmount();

    const pdf = renderLightbox({ index: 1 });
    fireEvent.click(screen.getByRole('button', { name: 'Previous media' }));
    expect(pdf.onNavigate).toHaveBeenLastCalledWith(0); // back to the image
  });

  it('wraps around at both ends', () => {
    cleanup();
    const atLast = renderLightbox({ index: 2 });
    fireEvent.click(screen.getByRole('button', { name: 'Next media' }));
    expect(atLast.onNavigate).toHaveBeenLastCalledWith(0);
    atLast.unmount();

    const atFirst = renderLightbox({ index: 0 });
    fireEvent.click(screen.getByRole('button', { name: 'Previous media' }));
    expect(atFirst.onNavigate).toHaveBeenLastCalledWith(2);
  });

  it('hides the arrows (only the close button) for a single item', () => {
    cleanup();
    renderLightbox({ items: [items[0]] });
    const buttons = document.querySelectorAll('button');
    expect(buttons).toHaveLength(1);
    expect(buttons[0].getAttribute('aria-label')).toBe('Close viewer');
  });

  it('closes on Escape, the ✕ button, and the backdrop', () => {
    cleanup();
    const { onClose } = renderLightbox();
    fireEvent.keyDown(window, { key: 'Escape' });
    expect(onClose).toHaveBeenCalledTimes(1);

    fireEvent.click(screen.getByRole('button', { name: 'Close viewer' }));
    expect(onClose).toHaveBeenCalledTimes(2);

    const overlay = screen.getByRole('dialog');
    fireEvent.click(overlay);
    expect(onClose).toHaveBeenCalledTimes(3);
  });

  it('navigates with the ArrowLeft / ArrowRight keys', () => {
    cleanup();
    const { onNavigate } = renderLightbox({ index: 1 });
    fireEvent.keyDown(window, { key: 'ArrowLeft' });
    expect(onNavigate).toHaveBeenLastCalledWith(0);

    fireEvent.keyDown(window, { key: 'ArrowRight' });
    // index prop is still 1 for this mounted instance → (1 + 1) % 3 = 2
    expect(onNavigate).toHaveBeenLastCalledWith(2);
  });

  it('shows the "current / total" counter', () => {
    cleanup();
    renderLightbox({ index: 1 });
    expect(document.body.textContent).toContain('2 / 3');
  });
});

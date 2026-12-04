// @vitest-environment happy-dom
/**
 * The renderer's lightbox wiring (the surfaces' contract):
 *   - without `lightbox`, inline images stay plain `<img>` (no button role),
 *   - with `lightbox`, every image is clickable and every inline PDF gains a
 *     ⤢ expand button; either opens the dialog showing that item, arrows step
 *     through the body's viewable media (images + PDFs) in order, and Escape
 *     returns to the content.
 */
import { describe, expect, it } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import MarkdownMediaRenderer from './MarkdownMediaRenderer';

const CONTENT =
  'intro text ![cat](/uploads/media/cat.png) middle ![dog](/uploads/media/dog.png) outro';

const CONTENT_WITH_PDF =
  'intro ![cat](/uploads/media/cat.png) then ![report](/uploads/media/report.pdf) after';

describe('MarkdownMediaRenderer lightbox', () => {
  it('keeps images plain when the lightbox is not enabled', () => {
    cleanup();
    const { container } = render(<MarkdownMediaRenderer content={CONTENT} />);
    const imgs = container.querySelectorAll('img');
    expect(imgs).toHaveLength(2);
    for (const img of imgs) expect(img.getAttribute('role')).toBeNull();
  });

  it('makes every image a clickable "enlarge" control when enabled', () => {
    cleanup();
    const { container } = render(<MarkdownMediaRenderer content={CONTENT} lightbox />);
    const imgs = container.querySelectorAll('img');
    expect(imgs).toHaveLength(2);
    for (const img of imgs) {
      expect(img.getAttribute('role')).toBe('button');
      expect(img.getAttribute('tabindex')).toBe('0');
    }
  });

  it('opens on image click with that image presented, in content order', () => {
    cleanup();
    const { container } = render(<MarkdownMediaRenderer content={CONTENT} lightbox />);
    const imgs = container.querySelectorAll('img');

    fireEvent.click(imgs[0]);
    let dialog = screen.getByRole('dialog');
    expect((dialog.querySelector('img') as HTMLImageElement).getAttribute('src')).toBe(
      '/uploads/media/cat.png',
    );

    fireEvent.click(screen.getByRole('button', { name: 'Next media' }));
    dialog = screen.getByRole('dialog');
    expect((dialog.querySelector('img') as HTMLImageElement).getAttribute('src')).toBe(
      '/uploads/media/dog.png',
    );
  });

  it('closes on Escape and returns to the post content', () => {
    cleanup();
    const { container } = render(<MarkdownMediaRenderer content={CONTENT} lightbox />);
    fireEvent.click(container.querySelectorAll('img')[0]);
    expect(screen.getByRole('dialog')).toBeTruthy();

    fireEvent.keyDown(window, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
    // The inline images are still there — back on the post.
    expect(container.querySelectorAll('img')).toHaveLength(2);
  });

  it('does not render the lightbox at all for media-less content', () => {
    cleanup();
    const { container } = render(<MarkdownMediaRenderer content="just text" lightbox />);
    expect(container.querySelectorAll('img')).toHaveLength(0);
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('makes an inline image clickable and gives an inline PDF a ⤢ expand button', () => {
    cleanup();
    const { container } = render(<MarkdownMediaRenderer content={CONTENT_WITH_PDF} lightbox />);
    // The image is a clickable "enlarge" control.
    const img = container.querySelector('img');
    expect(img).toBeTruthy();
    expect(img?.getAttribute('role')).toBe('button');
    // The inline PDF renders an <iframe> plus a ⤢ expand button.
    expect(container.querySelector('iframe')).toBeTruthy();
    expect(container.querySelector('button[aria-label*="full-screen"]')).toBeTruthy();
  });

  it('opens the PDF full-screen reader from the ⤢ expand button', () => {
    cleanup();
    const { container } = render(<MarkdownMediaRenderer content={CONTENT_WITH_PDF} lightbox />);
    const expandBtn = container.querySelector(
      'button[aria-label*="full-screen"]',
    ) as HTMLButtonElement;
    fireEvent.click(expandBtn);
    // The dialog presents the PDF as an <iframe>, not an <img>.
    const dialog = screen.getByRole('dialog');
    expect((dialog.querySelector('iframe') as HTMLIFrameElement).getAttribute('src')).toBe(
      '/uploads/media/report.pdf',
    );
    expect(dialog.querySelector('img')).toBeNull();
  });

  it('steps from the image to the PDF with the arrows, in content order', () => {
    cleanup();
    const { container } = render(<MarkdownMediaRenderer content={CONTENT_WITH_PDF} lightbox />);
    // Open on the image.
    fireEvent.click(container.querySelector('img') as HTMLImageElement);
    let dialog = screen.getByRole('dialog');
    expect((dialog.querySelector('img') as HTMLImageElement).getAttribute('src')).toBe(
      '/uploads/media/cat.png',
    );
    // Step forward to the PDF.
    fireEvent.click(screen.getByRole('button', { name: 'Next media' }));
    dialog = screen.getByRole('dialog');
    expect((dialog.querySelector('iframe') as HTMLIFrameElement).getAttribute('src')).toBe(
      '/uploads/media/report.pdf',
    );
  });
});

describe('MarkdownMediaRenderer text-fragment styling (PostCard path)', () => {
  // Regression: when `textFragmentClassName` is set (PostCard), inline markdown
  // in text segments must still be *parsed* — links render as real <a> and the
  // class is applied as a wrapper — instead of printing the raw source text.
  const CONTENT_WITH_LINKS =
    'Watch this: [a video](https://www.youtube.com/watch?v=abc123) ' +
    'and see the [docs](https://example.com/guide). ![cat](/uploads/media/cat.png) end';

  it('renders inline markdown links — YouTube as a video embed, others as anchors — not raw text', () => {
    cleanup();
    const { container } = render(
      <MarkdownMediaRenderer content={CONTENT_WITH_LINKS} textFragmentClassName="fragmentClass" />,
    );
    // A pasted YouTube link shows the video embed (not a dead link, not raw text).
    expect(
      container.querySelector('iframe[src="https://www.youtube.com/embed/abc123"]'),
    ).toBeTruthy();
    // A regular external link is a real, clickable anchor.
    expect(container.querySelector('a[href="https://example.com/guide"]')).toBeTruthy();
    // The raw markdown must not leak out as visible source text.
    expect(container.textContent).not.toContain('[a video](');
    expect(container.textContent).not.toContain('[docs](');
  });

  it('applies the text-fragment class as a wrapper and still renders the media', () => {
    cleanup();
    const { container } = render(
      <MarkdownMediaRenderer content={CONTENT_WITH_LINKS} textFragmentClassName="fragmentClass" />,
    );
    const fragment = container.querySelector('.fragmentClass');
    expect(fragment).toBeTruthy();
    // The link lives inside the styled wrapper, not outside it.
    expect(fragment?.querySelector('a[href="https://example.com/guide"]')).toBeTruthy();
    expect(container.querySelector('img[src="/uploads/media/cat.png"]')).toBeTruthy();
  });
});

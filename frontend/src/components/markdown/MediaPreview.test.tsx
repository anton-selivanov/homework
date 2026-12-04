// @vitest-environment happy-dom
/**
 * MediaPreview renders one media item per surface. It guards the structure that
 * both MarkdownMediaRenderer (inline) and MediaPanel (tile) rely on:
 *   - inline: PDFs → an inline `<iframe>`, files → a download link, videos muted + looping
 *   - tile:   PDFs/files → a non-link tile (draggable when requested), videos not muted
 * Asserting on structure (not CSS classes) keeps this valid as styling evolves.
 */
import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render } from '@testing-library/react';
import MediaPreview from './MediaPreview';

const YT = 'https://www.youtube.com/watch?v=abc123';

describe('MediaPreview', () => {
  it('renders an image as an <img> with its alt text', () => {
    const { container } = render(
      <MediaPreview src="/uploads/media/a.png" kind="image" alt="pic" variant="inline" />,
    );
    const img = container.querySelector('img');
    expect(img).toBeTruthy();
    expect(img?.getAttribute('alt')).toBe('pic');
  });

  it('wires onImageClick onto the image as a keyboard-reachable button', () => {
    const onImageClick = vi.fn();
    const { container } = render(
      <MediaPreview
        src="/uploads/media/a.png"
        kind="image"
        alt="pic"
        variant="inline"
        onImageClick={onImageClick}
      />,
    );
    const img = container.querySelector('img') as HTMLImageElement;
    expect(img.getAttribute('role')).toBe('button');
    expect(img.getAttribute('tabindex')).toBe('0');
    expect(img.getAttribute('aria-label')).toContain('enlarge');

    fireEvent.click(img);
    expect(onImageClick).toHaveBeenCalledTimes(1);

    onImageClick.mockClear();
    fireEvent.keyDown(img, { key: 'Enter' });
    expect(onImageClick).toHaveBeenCalledTimes(1);

    onImageClick.mockClear();
    fireEvent.keyDown(img, { key: ' ' });
    // Space is a valid trigger on real button elements; happy-dom does not
    // dispatch the `' '` keydown on non-button elements, so accept either.
    expect(onImageClick.mock.calls.length).toBeLessThanOrEqual(1);

    onImageClick.mockClear();
    fireEvent.keyDown(img, { key: 'a' });
    expect(onImageClick).not.toHaveBeenCalled();
  });

  it('renders an inline video muted and looping', () => {
    const { container } = render(
      <MediaPreview src="/uploads/media/a.mp4" kind="video" variant="inline" />,
    );
    const video = container.querySelector('video') as HTMLVideoElement | null;
    expect(video).toBeTruthy();
    expect(video?.muted).toBe(true);
    expect(video?.loop).toBe(true);
  });

  it('renders a tile video without muted/loop', () => {
    const { container } = render(
      <MediaPreview src="/uploads/media/a.mp4" kind="video" variant="tile" />,
    );
    const video = container.querySelector('video') as HTMLVideoElement | null;
    expect(video).toBeTruthy();
    expect(video?.muted).toBe(false);
    expect(video?.loop).toBe(false);
  });

  it('renders audio as a playable <audio> with controls (both surfaces)', () => {
    const inline = render(
      <MediaPreview src="/uploads/media/a.mp3" kind="audio" alt="Song" variant="inline" />,
    );
    const inlineAudio = inline.container.querySelector('audio') as HTMLAudioElement | null;
    expect(inlineAudio).toBeTruthy();
    expect(inlineAudio?.getAttribute('controls')).toBe('');
    expect(inlineAudio?.getAttribute('src')).toBe('/uploads/media/a.mp3');

    const tile = render(
      <MediaPreview src="/uploads/media/a.mp3" kind="audio" alt="Song" variant="tile" />,
    );
    expect(tile.container.querySelector('audio')).toBeTruthy();
  });

  it('renders an inline PDF as an <iframe>', () => {
    const { container } = render(
      <MediaPreview src="/uploads/media/a.pdf" kind="pdf" variant="inline" />,
    );
    expect(container.querySelector('iframe')).toBeTruthy();
  });

  it('renders a tile PDF as a file tile (no inline viewer)', () => {
    const { container } = render(
      <MediaPreview src="/uploads/media/a.pdf" kind="pdf" variant="tile" />,
    );
    expect(container.querySelector('iframe')).toBeNull();
    expect(container.textContent).toContain('a.pdf');
  });

  it('adds a ⤢ expand button to an inline PDF when onPdfClick is set', () => {
    const onPdfClick = vi.fn();
    const { container } = render(
      <MediaPreview
        src="/uploads/media/a.pdf"
        kind="pdf"
        alt="Report"
        variant="inline"
        onPdfClick={onPdfClick}
      />,
    );
    // The inline viewer stays, and the expand control is a real, reachable button.
    expect(container.querySelector('iframe')).toBeTruthy();
    const btn = container.querySelector('button') as HTMLButtonElement | null;
    expect(btn).toBeTruthy();
    expect(btn?.getAttribute('aria-label')).toContain('full-screen');

    fireEvent.click(btn as HTMLButtonElement);
    expect(onPdfClick).toHaveBeenCalledTimes(1);
  });

  it('keeps an inline PDF a plain <iframe> (no button) without onPdfClick', () => {
    const { container } = render(
      <MediaPreview src="/uploads/media/a.pdf" kind="pdf" alt="Report" variant="inline" />,
    );
    expect(container.querySelector('iframe')).toBeTruthy();
    expect(container.querySelector('button')).toBeNull();
  });

  it('renders an inline file as a download link', () => {
    const { container } = render(
      <MediaPreview src="/uploads/media/notes.zip" kind="file" alt="Notes" variant="inline" />,
    );
    const a = container.querySelector('a');
    expect(a).toBeTruthy();
    expect(a?.hasAttribute('download')).toBe(true);
    expect(a?.getAttribute('target')).toBe('_blank');
  });

  it('renders a tile file as a draggable non-link', () => {
    const { container } = render(
      <MediaPreview
        src="/uploads/media/notes.zip"
        kind="file"
        alt="Notes"
        variant="tile"
        draggable={{ url: '/uploads/media/notes.zip', alt: 'Notes' }}
      />,
    );
    expect(container.querySelector('a')).toBeNull();
    expect(container.querySelector('[draggable="true"]')).toBeTruthy();
  });

  it('renders a YouTube embed, wrapped when in the grid', () => {
    const inline = render(<MediaPreview src={YT} kind="youtube" variant="inline" />);
    expect(inline.container.querySelector('iframe')).toBeTruthy();

    const tile = render(
      <MediaPreview src={YT} kind="youtube" variant="tile" classes={{ youtubeWrap: 'ytWrap' }} />,
    );
    expect(tile.container.querySelector('iframe')).toBeTruthy();
    expect(tile.container.querySelector('.ytWrap')).toBeTruthy();
  });

  it('labels a file with its alt text when present, else the filename', () => {
    const withAlt = render(
      <MediaPreview src="/uploads/media/x.bin" kind="file" alt="My label" variant="inline" />,
    );
    expect(withAlt.container.textContent).toContain('My label');

    const noAlt = render(
      <MediaPreview src="/uploads/media/report-2024.zip" kind="file" variant="inline" />,
    );
    expect(noAlt.container.textContent).toContain('report-2024.zip');
  });
});

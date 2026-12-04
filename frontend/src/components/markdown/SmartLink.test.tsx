// @vitest-environment happy-dom
/**
 * SmartLink renders markdown links: internal app paths (errand / post /
 * occasion) become styled SPA router links, external links open in a new
 * tab, and anything else falls back to a plain anchor.
 */
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import SmartLink from './SmartLink';

function renderLink(href: string, label = 'Click') {
  return render(
    <MemoryRouter>
      <SmartLink href={href}>{label}</SmartLink>
    </MemoryRouter>,
  );
}

describe('SmartLink', () => {
  it('renders an errand reference as an SPA link', () => {
    renderLink('/errands/123', 'Review this');
    const link = screen.getByRole('link', { name: /Review this/ });
    expect(link.getAttribute('href')).toBe('/errands/123');
  });

  it('renders a post reference as an SPA link', () => {
    renderLink('/posts/45', 'Chapter notes');
    const link = screen.getByRole('link', { name: /Chapter notes/ });
    expect(link.getAttribute('href')).toBe('/posts/45');
  });

  it('renders an occasion reference as an SPA link', () => {
    renderLink('/schedule/occasion?occasionId=4', 'Lab');
    const link = screen.getByRole('link', { name: /Lab/ });
    expect(link.getAttribute('href')).toBe('/schedule/occasion?occasionId=4');
  });

  it('does not treat a bare /schedule path as an occasion reference', () => {
    renderLink('/schedule', 'Calendar');
    const link = screen.getByRole('link', { name: /Calendar/ });
    // Falls back to the plain anchor (original href, no SPA behavior).
    expect(link.getAttribute('href')).toBe('/schedule');
  });

  it('opens external links in a new tab', () => {
    renderLink('https://example.com', 'Example');
    const link = screen.getByRole('link', { name: /Example/ });
    expect(link.getAttribute('href')).toBe('https://example.com');
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toBe('noopener noreferrer');
  });

  it('renders an inline navigation link (plain) as a clean SPA link to the post', () => {
    renderLink('/posts/45?plain=1', 'Prev');
    const link = screen.getByRole('link', { name: /Prev/ });
    // The ?plain=1 marker is stripped — the destination is the clean post path.
    expect(link.getAttribute('href')).toBe('/posts/45');
  });

  it('renders an embeddable YouTube watch link as a video embed, not a dead link', () => {
    const { container } = renderLink('https://www.youtube.com/watch?v=abc123', 'Watch');
    const iframe = container.querySelector('iframe');
    expect(iframe).toBeTruthy();
    expect(iframe?.getAttribute('src')).toBe('https://www.youtube.com/embed/abc123');
  });

  it('renders a YouTube Shorts link as a video embed', () => {
    const { container } = renderLink(
      'https://youtube.com/shorts/69v8n1oiWpw?si=zTAnLhFr59VGRJq8',
      '2026 U14 Shengavit - Ararat',
    );
    const iframe = container.querySelector('iframe');
    expect(iframe).toBeTruthy();
    expect(iframe?.getAttribute('src')).toBe('https://www.youtube.com/embed/69v8n1oiWpw');
  });

  it('renders a youtu.be link as a video embed', () => {
    const { container } = renderLink('https://youtu.be/def456', 'Clip');
    const iframe = container.querySelector('iframe');
    expect(iframe).toBeTruthy();
    expect(iframe?.getAttribute('src')).toBe('https://www.youtube.com/embed/def456');
  });

  it('keeps a non-video YouTube URL (channel) as an external link', () => {
    renderLink('https://www.youtube.com/@somechannel', 'Channel');
    const link = screen.getByRole('link', { name: /Channel/ });
    expect(link.getAttribute('href')).toBe('https://www.youtube.com/@somechannel');
    expect(link.getAttribute('target')).toBe('_blank');
  });
});

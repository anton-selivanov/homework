/**
 * Link renderer for markdown content: internal references become SPA router
 * links with a domain style, external links open in a new tab.
 *
 * Supported internal references (plain markdown links with app paths):
 *   - `[⚑ Review this errand](/errands/123)` — errand reference (⚑ style)
 *   - `[📄 Chapter notes](/posts/45)`        — post reference (📄 style)
 *   - `[📅 Lab](/schedule/occasion?occasionId=4)` — occasion reference (📅 style)
 *   - `[Prev](/posts/45?plain=1)`            — inline nav link (borderless; a book's Prev/Contents/Next)
 *
 * Anything else (`mailto:`, anchors, unknown paths) renders as a normal
 * anchor, preserving prior behavior.
 */
import type { ComponentPropsWithoutRef } from 'react';
import { Link } from 'react-router-dom';
import styles from './SmartLink.module.css';
import YouTubeRenderer from './YouTubeRenderer';
import { getYouTubeVideoId } from '../../utils/media/mediaUrl';

type AnchorProps = ComponentPropsWithoutRef<'a'> & { node?: unknown };

const ERRAND_PATH = /^\/errands\/\d+$/;
const POST_PATH = /^\/posts\/\d+$/;
const POST_PLAIN = /^\/posts\/\d+\?plain=1$/;
const OCCASION_PATH = /^\/schedule\/occasion\?occasionId=\d+$/;
const EXTERNAL = /^https?:\/\//i;

export default function SmartLink({ href, children }: AnchorProps) {
  const to = typeof href === 'string' ? href : undefined;

  if (to && OCCASION_PATH.test(to)) {
    return (
      <Link to={to} className={styles.occasionLink}>
        <span className={styles.icon} aria-hidden="true">
          📅
        </span>
        {children}
      </Link>
    );
  }

  if (to && ERRAND_PATH.test(to)) {
    return (
      <Link to={to} className={styles.errandLink}>
        {children}
      </Link>
    );
  }

  // Inline navigation link (the book's `← Prev · Contents · Next →`): a clean,
  // borderless SPA link rather than the cross-reference pill. `?plain=1` is the
  // marker; it is stripped before navigating so the resulting URL stays clean.
  if (to && POST_PLAIN.test(to)) {
    return (
      <Link to={to.replace(/\?plain=1$/, '')} className={styles.plainLink}>
        {children}
      </Link>
    );
  }

  if (to && POST_PATH.test(to)) {
    return (
      <Link to={to} className={styles.postLink}>
        <span className={styles.icon} aria-hidden="true">
          📄
        </span>
        {children}
      </Link>
    );
  }

  // A pasted YouTube *video* URL used as a link — `[text](https://youtu.be/…)`,
  // `[text](https://youtube.com/watch?v=…)`, `[text](https://youtube.com/shorts/…)`
  // — renders the same 16:9 embed the `![alt](youtube…)` media form uses, so it
  // shows the video instead of a dead link. Non-video YouTube URLs (a channel,
  // playlist, …) have no extractable ID and fall through to a normal link.
  if (to && getYouTubeVideoId(to)) {
    return <YouTubeRenderer url={to} />;
  }

  if (to && EXTERNAL.test(to)) {
    return (
      <a href={to} target="_blank" rel="noopener noreferrer" className={styles.externalLink}>
        {children}
      </a>
    );
  }

  return <a href={href}>{children}</a>;
}

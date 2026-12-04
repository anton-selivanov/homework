import styles from './MarkdownPreview.module.css';
import MarkdownMediaRenderer from './MarkdownMediaRenderer';
import type { PendingMedia } from '../../types';

interface MarkdownPreviewProps {
  content: string;
  media: PendingMedia[];
}

/**
 * High-level, media-aware markdown preview: renders a "Preview" header and
 * displays pending (not-yet-uploaded) media via their local `blob:` preview
 * URLs. Use this in the post editor, where `media` (PendingMedia[]) is
 * available.
 *
 * Contrast with `MarkdownMediaRenderer`: the low-level renderer with no
 * header and no pending-media handling — use it for plain markdown content
 * (e.g. occasion descriptions) that references only server URLs.
 *
 * Supports images, videos, YouTube embeds, and file downloads.
 */
export default function MarkdownPreview({ content, media }: MarkdownPreviewProps): React.ReactNode {
  if (!content) return null;

  return (
    <div className={styles.previewPane}>
      <h4>Preview</h4>
      <div className={styles.previewContent}>
        <MarkdownMediaRenderer content={content} media={media} />
      </div>
    </div>
  );
}

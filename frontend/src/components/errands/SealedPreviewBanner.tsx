/**
 * The owner "view as assignee" preview banner — shown inside
 * `SealedErrandView` while the owner previews the sealed view.
 * Presentational only: the toggle state lives in `useErrandDetailMode`.
 */
import Button from '../ui/Button';
import styles from './SealedPreviewBanner.module.css';

interface SealedPreviewBannerProps {
  /** The errand's assignee's name — who the preview is of. */
  sealedFor: string;
  /** Exit the preview (back to the editor view). */
  onExit: () => void;
}

export default function SealedPreviewBanner({ sealedFor, onExit }: SealedPreviewBannerProps) {
  return (
    <div className={styles.previewBanner}>
      <span>
        Preview — this is exactly what <strong>{sealedFor}</strong> sees on this errand.
      </span>
      <Button variant="ghost" size="sm" onClick={onExit}>
        Exit preview
      </Button>
    </div>
  );
}

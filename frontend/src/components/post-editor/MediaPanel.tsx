/**
 * Media management panel: file selection, preview grid, alt-text editing,
 * and delete for both pending (local) and server-uploaded media.
 *
 * Drag-and-drop contract with `MarkdownEditor`:
 *   - Each image preview is draggable. On `dragStart` we set
 *     `text/uri-list` (URL), `text/plain` (URL), and
 *     `application/x-alt-text` (alt text) on the DataTransfer.
 *   - The editor's textarea listens for `drop` and splices the
 *     corresponding `![alt](url)` markdown at the cursor.
 *
 * The file input is owned by the media manager (`fileInputRef` is passed in),
 * so there is a single owner of the input element.
 *
 * Error idiom: the server media operations (`onDeletePostMedia`,
 * `onUpdatePostMediaAltText`) throw on failure; this panel catches them and
 * surfaces the failure via `InlineBanner` (the documented idiom for
 * action failures). Rendering is delegated to `MediaTile`, a small
 * presentational card that handles pending and server media identically.
 */
import type { PostMedia, PendingMedia } from '../../types';
import styles from './MediaPanel.module.css';
import { normalizeUrl, getMediaKind, getKindFromMime } from '../../utils/media/mediaUrl';
import { useActionError } from '../../hooks/core/useActionError';
import InlineBanner from '../ui/InlineBanner';
import IconButton from '../ui/IconButton';
import Button from '../ui/Button';
import MediaPreview, { type MediaKind } from '../markdown/MediaPreview';

/** One item in the grid: either pending (local) or server-uploaded. */
type AllMedia = (PendingMedia & { isNew: true; index: number }) | (PostMedia & { isNew: false });

interface MediaPanelProps {
  media: PendingMedia[];
  postMedia: PostMedia[];
  onUpload: (files: FileList | null) => void;
  onRemove: (index: number) => void;
  onAltTextChange: (index: number, text: string) => void;
  /** Server delete. Throws on failure — this panel surfaces it. */
  onDeletePostMedia: (mediaId: number) => Promise<void>;
  /** Server alt-text update. Throws on failure — this panel surfaces it. Optional. */
  onUpdatePostMediaAltText?: (mediaId: number, altText: string) => Promise<void>;
  /** Optional: insert a media item into the editor (mobile touch affordance). */
  onInsert?: (src: string, alt: string) => void;
  /** Hidden file input ref owned by the media manager. */
  fileInputRef: React.RefObject<HTMLInputElement | null>;
}

interface MediaTileProps {
  /** What to display (blob preview for pending, canonical URL for server). */
  src: string;
  /** Rendering kind (see {@link MediaKind}): image / video / YouTube / file (incl. PDF). */
  kind: MediaKind;
  altText: string;
  /**
   * URL to attach to the drag DataTransfer (images only). When absent the
   * tile is not draggable.
   */
  dragUrl?: string;
  dragAlt?: string;
  onRemove: (e: React.MouseEvent) => void;
  /** When absent the alt-text input is not rendered (server media case). */
  onAltTextChange?: (text: string) => void;
  /** Optional: insert this media into the editor (mobile touch affordance). */
  onInsert?: (src: string, alt: string) => void;
}

/** Unified card for one media item. Stateless — all behavior via callbacks. */
function MediaTile({
  src,
  kind,
  altText,
  dragUrl,
  dragAlt,
  onRemove,
  onAltTextChange,
  onInsert,
}: MediaTileProps) {
  return (
    <div className={styles.imagePanelItem}>
      <MediaPreview
        src={src}
        kind={kind}
        alt={altText}
        variant="tile"
        classes={{
          video: styles.videoPreview,
          audio: styles.audioPreview,
          youtubeWrap: styles.youtubePreview,
          file: styles.fileTile,
          fileIcon: styles.fileTileIcon,
          fileName: styles.fileTileName,
        }}
        iconSize={24}
        iconStrokeWidth={1.5}
        draggable={dragUrl ? { url: dragUrl, alt: dragAlt ?? '' } : undefined}
      />
      {/* The × remove control renders through the shared `ui/IconButton`;
          this module keeps only the tile-specific chrome (the absolute
          overlay position + dark circle, `.removeImageBtn`). */}
      <IconButton icon="×" label="Remove" onClick={onRemove} className={styles.removeImageBtn} />
      {onAltTextChange && (
        <input
          type="text"
          placeholder="Alt text"
          value={altText}
          onChange={(e) => onAltTextChange(e.target.value)}
          className={styles.altTextInput}
        />
      )}
      {/* "Insert" (the mobile touch replacement for drag-and-drop) is the
          shared `ui/Button` (secondary/sm); only the top gap stays local. */}
      {onInsert && (
        <Button
          variant="secondary"
          size="sm"
          className={styles.insertBtn}
          onClick={() => onInsert(src, altText)}
        >
          Insert
        </Button>
      )}
    </div>
  );
}

export default function MediaPanel({
  media,
  postMedia,
  onUpload,
  onRemove,
  onAltTextChange,
  onDeletePostMedia,
  onUpdatePostMediaAltText,
  onInsert,
  fileInputRef,
}: MediaPanelProps) {
  // Local action-failure surface for server media operations (delete / alt-text),
  // which now throw instead of returning a success flag.
  const action = useActionError('Media action failed');

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    onUpload(e.target.files);
    // Reset the input value so the next selection always triggers onChange
    if (fileInputRef.current) {
      fileInputRef.current.value = '';
    }
  };

  // Pending first, then server — pending has an index for callbacks.
  const allMedia: AllMedia[] = [
    ...media.map((med, index) => ({ ...med, isNew: true as const, index })),
    ...postMedia.map((med) => ({ ...med, isNew: false as const })),
  ];

  return (
    <div className={styles.field}>
      <label>Media</label>
      {action.error && (
        <div style={{ marginBottom: 12 }}>
          <InlineBanner tone="error" message={action.error} onDismiss={action.clear} />
        </div>
      )}
      <input
        ref={fileInputRef}
        type="file"
        multiple
        onChange={handleFileChange}
        className={styles.fileInput}
        id="media-file-input"
      />
      <label htmlFor="media-file-input" className={styles.fileTrigger}>
        {allMedia.length === 0 ? 'Click to select media' : '+ Add more media'}
      </label>
      {allMedia.length > 0 && (
        <div className={styles.imagePanel}>
          <div className={styles.imagePanelSectionLabel}>All Media ({allMedia.length} total)</div>
          <div className={styles.imagePanelGrid}>
            {allMedia.map((med) =>
              med.isNew ? (
                <MediaTile
                  key={`new-${med.index}`}
                  src={med.preview}
                  kind={getKindFromMime(med.file.type)}
                  altText={med.altText}
                  dragUrl={med.serverUrl || med.preview}
                  dragAlt={med.altText}
                  onRemove={() => onRemove(med.index)}
                  onAltTextChange={(text) => onAltTextChange(med.index, text)}
                  onInsert={onInsert}
                />
              ) : (
                <MediaTile
                  key={med.id}
                  src={normalizeUrl(med.mediaUrl)}
                  kind={getMediaKind(med.mediaUrl)}
                  altText={med.altText || ''}
                  dragUrl={normalizeUrl(med.mediaUrl)}
                  dragAlt={med.altText || ''}
                  onRemove={(e) => {
                    e.stopPropagation();
                    action.run(() => onDeletePostMedia(med.id));
                  }}
                  onAltTextChange={
                    onUpdatePostMediaAltText
                      ? (text) => action.run(() => onUpdatePostMediaAltText(med.id, text))
                      : undefined
                  }
                  onInsert={onInsert}
                />
              ),
            )}
          </div>
        </div>
      )}
    </div>
  );
}

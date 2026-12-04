/**
 * Composite editor: a formatting toolbar, an inline media drawer, and a
 * single content card.
 *
 * The content card holds a formatting toolbar, the markdown textarea (source
 * view), and the rendered preview — the view toggle (source by default)
 * switches between the last two in ONE box. The preview renders via
 * `MarkdownMediaRenderer` (pending-media aware) directly, so it keeps the same
 * box as the textarea without a redundant "Preview" header.
 *
 * The media tray (`MediaPanel`) is no longer a separate field above the card:
 * a `🖼 Media` toolbar button opens it as a drawer *inside* the card, between
 * the toolbar and the editor body. Insertion still works three ways — click a
 * tile's "Insert", drag a tile onto the textarea, or the cross-ref helpers —
 * all of which splice markdown at the tracked caret via `mediaManager.cursor`.
 *
 * All media operations are delegated to the media manager object passed as a
 * single prop; text formatting is delegated to the pure transforms in
 * `utils/markdownFormatting.ts` (see `MarkdownToolbar`). This component stays
 * presentation-focused: it wires the toolbar's `applyMarkdown` to the live
 * textarea's value + selection, and owns the view + media-drawer state.
 *
 * Drag-and-drop contract with `MediaPanel`:
 *   - Media items are draggable; on `dragStart` the panel sets `text/uri-list`
 *     (URL), `text/plain` (URL), and `application/x-alt-text` (alt text).
 *   - The textarea accepts drops and calls `mediaManager.cursor.insertMedia`.
 */
import { useCallback, useRef, useState, type DragEvent, type ReactNode } from 'react';
import MediaPanel from './MediaPanel';
import MarkdownToolbar from './MarkdownToolbar';
import MarkdownMediaRenderer from '../markdown/MarkdownMediaRenderer';
import SegmentedControl from '../ui/SegmentedControl';
import type { UsePostMediaManagerReturn } from '../../hooks/posts/usePostMediaManager';
import { readMediaDragData } from '../../utils/media/mediaDrag';
import type { MarkdownTransform } from '../../utils/markdownFormatting';
import styles from './MarkdownEditor.module.css';
import EmptyState from '../ui/EmptyState';

interface MarkdownEditorProps {
  value: string;
  onChange: (value: string) => void;
  mediaManager: UsePostMediaManagerReturn;
  /** Field label rendered above the editor card (defaults to the post editor's copy). */
  label?: ReactNode;
  /** Textarea placeholder (defaults to the post editor's copy). */
  placeholder?: string;
}

/** The two views that share the content card. */
type EditorView = 'edit' | 'preview';

export default function MarkdownEditor({
  value,
  onChange,
  mediaManager,
  label = 'Content (Markdown) *',
  placeholder = 'Enter post content with markdown syntax (**bold**, *italic*, # headings, etc.)',
}: MarkdownEditorProps) {
  const { totalMediaCount } = mediaManager;
  const { insertMedia } = mediaManager.cursor;
  // Source view by default — the page opens to write.
  const [view, setView] = useState<EditorView>('edit');
  // The media drawer lives inside the card; off by default so the page opens
  // to writing, with the `🖼 Media` button (and its count badge) as the affordance.
  const [mediaOpen, setMediaOpen] = useState(false);

  const textareaRef = useRef<HTMLTextAreaElement | null>(null);

  /**
   * Resolve a pure markdown transform against the live textarea (value +
   * selection), write the new value back, then restore the selection + focus.
   * Guarded: only called when the textarea is mounted (source view).
   */
  const applyMarkdown = useCallback(
    (transform: MarkdownTransform) => {
      const ta = textareaRef.current;
      if (!ta) return;
      const text = ta.value;
      const start = ta.selectionStart ?? text.length;
      const end = ta.selectionEnd ?? text.length;
      const result = transform(text, start, end);
      onChange(result.value);
      requestAnimationFrame(() => {
        ta.focus();
        ta.setSelectionRange(result.selectionStart, result.selectionEnd);
      });
    },
    [onChange],
  );

  // Insert a media item at the tracked caret (tile "Insert" button — the touch
  // replacement for drag-and-drop, now available on every device).
  const handleInsert = useCallback(
    (url: string, alt: string) => insertMedia(url, alt),
    [insertMedia],
  );

  // Handle drop of media from MediaPanel into the editor
  const handleDrop = (e: DragEvent<HTMLTextAreaElement>) => {
    e.preventDefault();
    const pos = e.currentTarget.selectionStart ?? value.length;
    mediaManager.cursor.setPosition(pos);
    const { mediaUrl, altText } = readMediaDragData(e.dataTransfer);
    if (mediaUrl) {
      insertMedia(mediaUrl, altText);
    }
  };

  // Prevent default drag-over behavior (which would open the media in browser)
  const handleDragOver = (e: DragEvent<HTMLTextAreaElement>) => {
    e.preventDefault();
  };

  return (
    <div className={styles.field}>
      <label>{label}</label>
      {/* One card: formatting toolbar, an optional inline media drawer, and the
          source/preview body (both share one box; the toggle switches). */}
      <div className={styles.editorCard}>
        <div className={styles.toolbar}>
          <MarkdownToolbar
            applyMarkdown={applyMarkdown}
            active={view === 'edit'}
            onRequestEdit={() => setView('edit')}
            mediaCount={totalMediaCount}
            mediaOpen={mediaOpen}
            onToggleMedia={() => setMediaOpen((open) => !open)}
          />
          <SegmentedControl
            ariaLabel="Markdown view"
            value={view}
            onChange={(next) => setView(next as EditorView)}
            options={[
              { value: 'edit', label: '✏️', title: 'Markdown source view' },
              { value: 'preview', label: '👁️', title: 'Rendered preview' },
            ]}
          />
        </div>

        {mediaOpen && (
          <div className={styles.mediaDrawer}>
            <MediaPanel
              media={mediaManager.pending.items}
              postMedia={mediaManager.server.items}
              onUpload={mediaManager.pending.addFiles}
              onRemove={mediaManager.pending.removeAt}
              onAltTextChange={mediaManager.pending.updateAltText}
              onDeletePostMedia={mediaManager.server.delete}
              onUpdatePostMediaAltText={mediaManager.server.updateAltText}
              onInsert={handleInsert}
              fileInputRef={mediaManager.pending.fileInputRef}
            />
          </div>
        )}

        <div className={styles.editorBody}>
          {view === 'edit' ? (
            <textarea
              ref={textareaRef}
              value={value}
              onChange={(e) => onChange(e.target.value)}
              onFocus={(e) => {
                mediaManager.cursor.setPosition(e.target.selectionStart);
              }}
              onKeyUp={(e) => {
                const textarea = e.target as HTMLTextAreaElement;
                mediaManager.cursor.setPosition(textarea.selectionStart);
              }}
              onClick={(e) => {
                const textarea = e.target as HTMLTextAreaElement;
                mediaManager.cursor.setPosition(textarea.selectionStart);
              }}
              onDrop={handleDrop}
              onDragOver={handleDragOver}
              required
              rows={10}
              placeholder={placeholder}
              className={styles.editorTextarea}
            />
          ) : value ? (
            <MarkdownMediaRenderer content={value} media={mediaManager.pending.items} />
          ) : (
            <EmptyState
              icon={'\u{1F591}'}
              message="Nothing to preview yet — write some markdown in the source view first."
            />
          )}
        </div>
      </div>
      {/* Cross-reference tip below the content panel, matching the occasion edit page. */}
      <p className={styles.hint}>
        Cross-references: <code>[⚑ Title](/errands/123)</code> links an errand ·{' '}
        <code>[📄 Title](/posts/45)</code> links a post ·{' '}
        <code>[📅 Title](/schedule/occasion?occasionId=4)</code> links an occasion — copy a target's
        path with the 🔗 button on its page.
      </p>
    </div>
  );
}

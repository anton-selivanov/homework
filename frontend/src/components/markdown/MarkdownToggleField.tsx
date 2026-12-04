/**
 * Reusable markdown field with a unified edit/preview toggle.
 *
 * One card, two views (the post editor's `MarkdownEditor` pattern, minus the
 * media panel): a toolbar toggle switches between the markdown source
 * (textarea) and the rendered preview (`MarkdownMediaRenderer`). Source view
 * by default — the page opens to write. The two views share the same box, so
 * switching doesn't resize it.
 *
 * Shared by the occasion editor (which previously kept a separate "Preview"
 * panel) and the errand form (which previously had no preview). Both edit a
 * plain markdown description with no media manager; pass `media` to render
 * pending (blob:) media in the preview when that's ever needed.
 */
import { useState, type ReactNode } from 'react';
import type { PendingMedia } from '../../types';
import MarkdownMediaRenderer from './MarkdownMediaRenderer';
import SegmentedControl from '../ui/SegmentedControl';
import styles from './MarkdownToggleField.module.css';
import EmptyState from '../ui/EmptyState';

interface MarkdownToggleFieldProps {
  value: string;
  onChange: (value: string) => void;
  /** Label rendered above the card. */
  label: ReactNode;
  /** Optional id — applied to the textarea and wired to the label via htmlFor (a11y). */
  id?: string;
  /** Placeholder for the source textarea. */
  placeholder?: string;
  /** Hint rendered below the card (e.g. the cross-reference syntax). */
  hint?: ReactNode;
  /** Rows for the source textarea (resizeable from there). */
  rows?: number;
  /** Optional pending media for a media-aware preview (posts). Default none. */
  media?: PendingMedia[];
}

/** The two views that share the content card. */
type FieldView = 'edit' | 'preview';

export default function MarkdownToggleField({
  value,
  onChange,
  label,
  id,
  placeholder,
  hint,
  rows = 5,
  media = [],
}: MarkdownToggleFieldProps) {
  // Source view by default — the page opens to write.
  const [view, setView] = useState<FieldView>('edit');

  return (
    <div className={styles.field}>
      <label className={styles.label} htmlFor={id}>
        {label}
      </label>

      {/* One card, two views: the markdown source (textarea) and the rendered
          preview share the same box; the toolbar toggle switches between them. */}
      <div className={styles.editorCard}>
        <div className={styles.toolbar}>
          <SegmentedControl
            ariaLabel="Markdown view"
            value={view}
            onChange={(next) => setView(next as FieldView)}
            options={[
              { value: 'edit', label: '✏️', title: 'Markdown source view' },
              { value: 'preview', label: '👁️', title: 'Rendered preview' },
            ]}
          />
        </div>
        <div className={styles.editorBody}>
          {view === 'edit' ? (
            <textarea
              id={id}
              value={value}
              onChange={(e) => onChange(e.target.value)}
              placeholder={placeholder}
              rows={rows}
              className={styles.editorTextarea}
            />
          ) : value ? (
            <MarkdownMediaRenderer content={value} media={media} />
          ) : (
            <EmptyState
              icon={'\u{1F591}'}
              message="Nothing to preview yet — write some markdown in the source view first."
            />
          )}
        </div>
      </div>

      {hint && <p className={styles.hint}>{hint}</p>}
    </div>
  );
}

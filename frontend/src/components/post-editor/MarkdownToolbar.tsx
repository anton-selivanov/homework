/**
 * Formatting toolbar for the post editor's markdown textarea.
 *
 * Thin and presentational: it composes `IconButton`s and two native selects
 * (Heading / Table presets) over the pure transforms in
 * `utils/markdownFormatting.ts`. Each control calls `applyMarkdown`, which the
 * editor resolves against the live caret — so this component never touches the
 * DOM or the selection itself.
 *
 * Pressing a control while the card is in *preview* view just switches back to
 * source view (there is no caret to act on); in source view it applies the
 * transform. The `🖼 Media` button is the exception — it toggles the inline
 * `MediaPanel` drawer rather than transforming text.
 */
import type { ReactNode } from 'react';
import IconButton from '../ui/IconButton';
import {
  toggleWrap,
  toggleLinePrefix,
  toggleNumberedList,
  wrapCodeBlock,
  insertRule,
  insertLink,
  insertTable,
  type MarkdownTransform,
} from '../../utils/markdownFormatting';
import styles from './MarkdownToolbar.module.css';

interface MarkdownToolbarProps {
  /** Apply a pure markdown transform (see `utils/markdownFormatting.ts`). */
  applyMarkdown: (transform: MarkdownTransform) => void;
  /** Formatting controls act on the live textarea only in source view. */
  active: boolean;
  /** Switch to source view (called when a control is pressed in preview). */
  onRequestEdit: () => void;
  /** Total media count — drives the `🖼 Media` badge. */
  mediaCount: number;
  /** Whether the inline media drawer is open (drives the active state). */
  mediaOpen: boolean;
  /** Toggle the inline media drawer. */
  onToggleMedia: () => void;
}

interface ControlBase {
  applyMarkdown: (transform: MarkdownTransform) => void;
  active: boolean;
  onRequestEdit: () => void;
}

function FormatControl({
  applyMarkdown,
  active,
  onRequestEdit,
  glyph,
  label,
  transform,
}: ControlBase & { glyph: ReactNode; label: string; transform: MarkdownTransform }) {
  return (
    <IconButton
      icon={glyph}
      label={label}
      onClick={() => {
        if (!active) {
          onRequestEdit();
          return;
        }
        applyMarkdown(transform);
      }}
    />
  );
}

/** A styled native `<select>` (Heading / Table) that resets to its label. */
function SelectControl({
  applyMarkdown,
  active,
  onRequestEdit,
  label,
  options,
  onPick,
}: ControlBase & {
  label: string;
  options: { value: string; label: string }[];
  onPick: (value: string) => MarkdownTransform;
}) {
  return (
    <span className={styles.select}>
      <select
        className={styles.selectEl}
        value=""
        aria-label={`Insert ${label}`}
        onChange={(e) => {
          const v = e.target.value;
          if (!v) return;
          if (!active) {
            onRequestEdit();
            return;
          }
          applyMarkdown(onPick(v));
        }}
      >
        <option value="" disabled>
          {label}
        </option>
        {options.map((o) => (
          <option key={o.value} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </span>
  );
}

export default function MarkdownToolbar({
  applyMarkdown,
  active,
  onRequestEdit,
  mediaCount,
  mediaOpen,
  onToggleMedia,
}: MarkdownToolbarProps) {
  const base = { applyMarkdown, active, onRequestEdit };
  return (
    <div className={styles.toolbar} role="toolbar" aria-label="Markdown formatting">
      {/* Inline */}
      <FormatControl
        {...base}
        glyph={<strong>B</strong>}
        label="Bold"
        transform={(v, s, e) => toggleWrap(v, s, e, '**', 'bold')}
      />
      <FormatControl
        {...base}
        glyph={<em>I</em>}
        label="Italic"
        transform={(v, s, e) => toggleWrap(v, s, e, '*', 'italic')}
      />
      <FormatControl
        {...base}
        glyph={<s>S</s>}
        label="Strikethrough"
        transform={(v, s, e) => toggleWrap(v, s, e, '~~', 'strike')}
      />
      <FormatControl
        {...base}
        glyph={'</>'}
        label="Inline code"
        transform={(v, s, e) => toggleWrap(v, s, e, '`', 'code')}
      />

      <span className={styles.sep} aria-hidden="true" />

      {/* Structure */}
      <SelectControl
        {...base}
        label="Heading"
        options={[
          { value: '1', label: 'Heading 1' },
          { value: '2', label: 'Heading 2' },
          { value: '3', label: 'Heading 3' },
        ]}
        onPick={(n) => (v, s, e) => toggleLinePrefix(v, s, e, '#'.repeat(Number(n)) + ' ')}
      />
      <FormatControl
        {...base}
        glyph="•"
        label="Bullet list"
        transform={(v, s, e) => toggleLinePrefix(v, s, e, '- ')}
      />
      <FormatControl
        {...base}
        glyph="1."
        label="Numbered list"
        transform={(v, s, e) => toggleNumberedList(v, s, e)}
      />
      <FormatControl
        {...base}
        glyph="☑"
        label="Task list"
        transform={(v, s, e) => toggleLinePrefix(v, s, e, '- [ ] ')}
      />

      <span className={styles.sep} aria-hidden="true" />

      {/* Blocks */}
      <FormatControl
        {...base}
        glyph="❝"
        label="Blockquote"
        transform={(v, s, e) => toggleLinePrefix(v, s, e, '> ')}
      />
      <FormatControl
        {...base}
        glyph={'```'}
        label="Code block"
        transform={(v, s, e) => wrapCodeBlock(v, s, e)}
      />
      <FormatControl
        {...base}
        glyph="—"
        label="Horizontal rule"
        transform={(v, s) => insertRule(v, s)}
      />

      <span className={styles.sep} aria-hidden="true" />

      {/* Insert */}
      <FormatControl
        {...base}
        glyph="🔗"
        label="Insert link"
        transform={(v, s, e) => insertLink(v, s, e)}
      />
      <SelectControl
        {...base}
        label="Table"
        options={[
          { value: '2', label: '2 columns' },
          { value: '3', label: '3 columns' },
          { value: '4', label: '4 columns' },
        ]}
        onPick={(n) => (v, s) => insertTable(v, s, Number(n))}
      />

      <span className={styles.sep} aria-hidden="true" />

      {/* Media (opens the inline drawer) */}
      <button
        type="button"
        className={mediaOpen ? `${styles.mediaBtn} ${styles.mediaBtnActive}` : styles.mediaBtn}
        aria-pressed={mediaOpen}
        aria-label={mediaCount > 0 ? `Media (${mediaCount})` : 'Add media'}
        title={mediaCount > 0 ? `Media (${mediaCount})` : 'Add media'}
        onClick={onToggleMedia}
      >
        🖼
        {mediaCount > 0 ? <span className={styles.badge}>{mediaCount}</span> : null}
      </button>
    </div>
  );
}

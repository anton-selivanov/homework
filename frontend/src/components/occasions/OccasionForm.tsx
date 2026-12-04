/**
 * The occasion create/edit form — the single source of truth for the form's
 * field JSX (title, subject, start/end, location, color, description).
 *
 * Presentational only, mirroring `errands/ErrandForm` and
 * `post-editor/PostEditorForm`: it takes an instance of the shared
 * `useOccasionForm` hook (the documented form-hook contract) plus the media
 * manager for the description body, so the host owns all state and the occasion
 * surface (and any future occasion-edit surface) can't drift from the others.
 */
import type { UseOccasionFormReturn } from '../../hooks/occasions/useOccasionForm';
import type { UsePostMediaManagerReturn } from '../../hooks/posts/usePostMediaManager';
import { useMediaContent } from '../../context/MediaContentContext';
import { DateTimeRow } from './DateTimeRow';
import ColorPicker from '../ui/ColorPicker';
import Field from '../ui/Field';
import TextField from '../ui/TextField';
import SelectField from '../ui/SelectField';
import MarkdownEditor from '../post-editor/MarkdownEditor';
import { fieldGridColumns } from '../../utils/layout';
import styles from './OccasionForm.module.css';

interface OccasionFormProps {
  /** The shared `useOccasionForm` instance (the form-hook contract). */
  form: UseOccasionFormReturn;
  /** The media manager for the description body (lives in `MediaContentContext`). */
  mediaManager: UsePostMediaManagerReturn;
  /** The user's layout column count (1–4) for the compact field grid. */
  columns?: number;
}

export default function OccasionForm({ form, mediaManager, columns = 1 }: OccasionFormProps) {
  // The description body lives in `MediaContentContext` (the post editor's ADR)
  // — read it here so this component stays decoupled from the form hook.
  const { content, setContent } = useMediaContent();

  return (
    <div className={`ui-card ${styles.card}`}>
      {/* Title / Subject share a 2-track grid when the layout is 2+ columns
          (single stacked row at 1) - the same pairing as the post editor. */}
      <div
        className={styles.fieldGrid}
        style={{ gridTemplateColumns: fieldGridColumns(columns, 2) }}
      >
        <TextField
          label="Title"
          required
          value={form.title}
          onChange={form.setTitle}
          placeholder="Occasion title"
        />

        <SelectField
          label="Subject"
          required
          value={form.subjectId}
          onChange={(v) => form.setSubjectId(v)}
          placeholder="— select a subject —"
          options={form.subjects.map((s) => ({ value: s.id, label: s.name }))}
        />
      </div>

      {/* Start / End share a 2-track grid when the layout is 2+ columns
          (single stacked row at 1, via `fieldGridColumns`). */}
      <div
        className={styles.fieldGrid}
        style={{ gridTemplateColumns: fieldGridColumns(columns, 2) }}
      >
        <DateTimeRow
          dateLabel="Start Date"
          timeLabel="Start Time"
          value={form.start}
          onChange={form.updateStart}
        />

        <DateTimeRow
          dateLabel="End Date"
          timeLabel="End Time"
          value={form.end}
          onChange={form.updateEnd}
        />
      </div>

      {/* Location / Color share a 2-track grid when the layout is 2+ columns
          (single stacked row at 1, via `fieldGridColumns`). */}
      <div
        className={styles.fieldGrid}
        style={{ gridTemplateColumns: fieldGridColumns(columns, 2) }}
      >
        <TextField
          label="Location"
          value={form.location}
          onChange={form.setLocation}
          placeholder="Location"
        />

        <Field label="Color">
          <ColorPicker color={form.color} onColorChange={form.setColor} />
        </Field>
      </div>

      <MarkdownEditor
        value={content}
        onChange={setContent}
        mediaManager={mediaManager}
        label="Description (supports Markdown)"
        placeholder="Describe the occasion (Markdown supported)"
      />
    </div>
  );
}

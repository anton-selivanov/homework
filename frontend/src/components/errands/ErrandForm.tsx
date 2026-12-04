/**
 * The shared create/edit form for an errand (title, description, kind, due
 * date, assignee, subject, recurrence) — the single source of truth for the
 * form's JSX, so the create and edit paths can never drift.
 *
 * Hosted in the same idiom as `post-editor/PostEditorForm`:
 *   - Create: `ErrandList` (via `ErrandCreator`), with `isEditing === false`
 *   - Edit:   `ErrandDetail` (inline, toggled by the ✏️ button)
 *
 * Presentational only: it takes an instance of the shared `useErrandForm`
 * hook (the documented form-hook contract) — the host owns the hook.
 * `ErrandDetail` keeps it at page level because the top bar's 💾 button also
 * drives `form.handleSave` / `form.canSave` / `form.saving`.
 *
 * Intentional host differences (both preserved, derived from `isEditing`):
 *   - Create: native `required` on the title, a "— default (you) —" assignee
 *     option, "Subject *" with a "— select a subject —" placeholder, and the
 *     Cancel/Save action row inside the card.
 *   - Edit:   `noValidate` (the save lives in the page's top bar), no
 *     assignee empty option, "Subject" with a "— none —" placeholder, and no
 *     action row.
 */
import { ERRAND_KINDS } from '../../types';
import type { ErrandKind } from '../../types';
import type { UseErrandFormReturn } from '../../hooks/errands/useErrandForm';
import styles from './ErrandForm.module.css';
import InlineBanner from '../ui/InlineBanner';
import FormActions from '../ui/FormActions';
import Button from '../ui/Button';
import CheckboxField from '../ui/CheckboxField';
import TextField from '../ui/TextField';
import SelectField from '../ui/SelectField';
import MarkdownEditor from '../post-editor/MarkdownEditor';
import { useMediaContent } from '../../context/MediaContentContext';
import type { UsePostMediaManagerReturn } from '../../hooks/posts/usePostMediaManager';
import { fieldGridColumns } from '../../utils/layout';
import { staffLabel } from '../../utils/names';
import { useSettings } from '../../context/SettingsContext';

interface ErrandFormProps {
  /** The shared `useErrandForm` instance (`isEditing` picks the host mode). */
  form: UseErrandFormReturn;
  /** The media manager for the description body (lives in `MediaContentContext`). */
  mediaManager: UsePostMediaManagerReturn;
  /** Section heading. Defaults to "Create Errand" / "Edit Errand" by mode. */
  heading?: string;
  /** Create context: when set, shows the Cancel button in the action row. */
  onCancel?: () => void;
  /** The user's layout column count (1–4) for the compact field grid — the
   *  page passes `usePageLayout().columns`; defaults to 1 (stacked). */
  columns?: number;
}

export default function ErrandForm({
  form,
  mediaManager,
  heading,
  onCancel,
  columns = 1,
}: ErrandFormProps) {
  const isCreate = !form.isEditing;
  const { content, setContent } = useMediaContent();
  const { settings } = useSettings();

  return (
    <section className={styles.container}>
      <h3>{heading ?? (isCreate ? 'Create Errand' : 'Edit Errand')}</h3>
      <form className={styles.form} onSubmit={form.handleSave} noValidate={form.isEditing}>
        {form.saveError && (
          <InlineBanner tone="error" message={form.saveError} onDismiss={form.clearErrors} />
        )}

        {/* Title / Subject share one row — side by side at 2+ columns, stacked
            at 1 (the same layout row as the post editor's Title/Subject). */}
        <div
          className={styles.fieldGrid}
          style={{ gridTemplateColumns: fieldGridColumns(columns, 2) }}
        >
          <TextField
            id="errand-title"
            label="Title"
            value={form.title}
            placeholder="e.g. Prepare Friday notes"
            onChange={form.setTitle}
            required={isCreate}
          />

          <SelectField
            id="errand-subject"
            label="Subject"
            value={form.subjectId}
            onChange={(v) => form.setSubjectId(v)}
            options={form.subjects.map((s) => ({ value: s.id, label: s.name }))}
            placeholder={isCreate ? '— select a subject —' : '— none —'}
            required={isCreate}
          />
        </div>

        <MarkdownEditor
          value={content}
          onChange={setContent}
          mediaManager={mediaManager}
          label="Description (markdown)"
          placeholder="Optional notes…"
        />

        {/* Due / Kind / Assignee share one N-column grid (1–3 tracks by the
            layout preference, via `fieldGridColumns`). */}
        <div
          className={styles.fieldGrid}
          style={{ gridTemplateColumns: fieldGridColumns(columns, 3) }}
        >
          <TextField
            id="errand-due"
            label="Due date"
            type="date"
            value={form.dueDate}
            onChange={form.setDueDate}
          />

          <SelectField
            id="errand-kind"
            label="Kind"
            value={form.kind}
            onChange={(v) => form.setKind(v as ErrandKind)}
            options={ERRAND_KINDS.map((k) => ({ value: k.value, label: k.label }))}
          />

          <SelectField
            id="errand-assignee"
            label="Assignee"
            value={form.assigneeId}
            onChange={(v) => form.setAssigneeId(v === '' ? '' : Number(v))}
            options={form.assignees.map((u) => ({
              value: u.id,
              label: `${staffLabel(u, settings.nameDisplay)}${u.role ? ` (${u.role})` : ''}`,
            }))}
            placeholder={isCreate ? '— default (you) —' : undefined}
          />
        </div>

        <div className={styles.field}>
          <CheckboxField
            id="errand-recurring"
            label="Recurring"
            checked={form.isRecurring}
            onChange={form.setIsRecurring}
          />
          {form.isRecurring && (
            <>
              <input
                className={styles.cronInput}
                value={form.recurrenceRule}
                onChange={(e) => form.setRecurrenceRule(e.target.value)}
                placeholder="0 0 8 * * *"
                spellCheck={false}
                aria-label="Recurrence rule (6-field cron: sec min hour day month weekday)"
              />
              <p className={styles.hint}>
                6-field cron — sec min hour day month weekday. e.g. <code>0 0 8 * * *</code> = 08:00
                daily, <code>0 0 9 * * 1</code> = 09:00 Mondays.
              </p>
            </>
          )}
        </div>

        {isCreate && (
          <FormActions onCancel={onCancel} cancelDisabled={form.saving}>
            <Button
              type="submit"
              loading={form.saving}
              loadingLabel="Saving…"
              disabled={!form.canSave}
            >
              Save
            </Button>
          </FormActions>
        )}
      </form>
    </section>
  );
}

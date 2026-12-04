/**
 * The shared Quiz create/edit fields (title + subject picker) — the
 * single source of truth for the quiz form's fields, so the create page
 * (`QuizNew`) and the inline "Edit quiz" form on `QuizDetail` can
 * never drift (both drive the shared `useQuizForm` hook).
 *
 * Presentational over the hook's field contract. Intentional host
 * differences, derived from `isCreate`: a title placeholder + `autoFocus` on
 * create. A subject is always required (the DB column is `NOT NULL`), so the
 * picker shows the disabled "Select a subject…" placeholder in both modes —
 * no "(optional)" hint, no "No subject" option.
 *
 * The host page keeps the surrounding `<form>` (submit handler, error banner,
 * action row) — this component owns the fields themselves.
 */
import type { Subject } from '../../types';
import styles from './QuizFormFields.module.css';
import { fieldGridColumns } from '../../utils/layout';
import TextField from '../ui/TextField';
import SelectField from '../ui/SelectField';

interface QuizFormFieldsProps {
  /** Options for the subject picker (from the shared form hook). */
  subjects: Subject[];
  title: string;
  setTitle: (value: string) => void;
  /** The quiz's subject id, or `''` when none is selected. */
  subjectId: string;
  setSubjectId: (value: string) => void;
  /** Create context (edit is the default). */
  isCreate?: boolean;
  /** The user's layout column count (1–4) for the field grid — the page
   *  passes `usePageLayout().columns`; defaults to 1 (stacked). */
  columns?: number;
}

export default function QuizFormFields({
  subjects,
  title,
  setTitle,
  subjectId,
  setSubjectId,
  isCreate = false,
  columns = 1,
}: QuizFormFieldsProps) {
  return (
    <div className={styles.fieldGrid} style={{ gridTemplateColumns: fieldGridColumns(columns, 2) }}>
      <TextField
        id="quiz-title"
        label="Title"
        value={title}
        onChange={setTitle}
        placeholder={isCreate ? 'e.g. Biology — unit 1' : undefined}
        autoFocus={isCreate}
      />

      <SelectField
        id="quiz-subject"
        label="Subject"
        value={subjectId}
        onChange={(v) => setSubjectId(v)}
        options={subjects.map((s) => ({ value: s.id, label: s.name }))}
        placeholder="Select a subject…"
      />
    </div>
  );
}

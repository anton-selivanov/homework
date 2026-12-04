/**
 * Create / edit a study post (title, subject, markdown body, and media) as a
 * standalone form — no modal chrome.
 *
 * Hosted on the wide page layouts (the same idiom as the quiz/errand
 * editors):
 *   - inline on `PostDetail` (edit mode, toggled by the ✏️ button)
 *   - `PostNew` (`/posts/new`, create)
 *
 * Presentational only: form state and the save flow live in `usePostForm`,
 * and the media lifecycle lives in `usePostMediaManager`. The editor's
 * markdown text is provided by `MediaContentProvider`, the single source of
 * truth shared with the media layer — so it must wrap `PostEditorFormBody`
 * (see the ADR in `ARCHITECTURE.md`).
 */
import type { Post, Subject } from '../../types';
import styles from './PostEditorForm.module.css';
import MarkdownEditor from './MarkdownEditor';
import { MediaContentProvider } from '../../context/MediaContentProvider';
import { useMediaContent } from '../../context/MediaContentContext';
import { usePostMediaManager } from '../../hooks/posts/usePostMediaManager';
import { usePostForm } from '../../hooks/posts/usePostForm';
import { getEditableText } from '../../utils/postText';
import InlineBanner from '../ui/InlineBanner';
import FormActions from '../ui/FormActions';
import Button from '../ui/Button';
import TextField from '../ui/TextField';
import SelectField from '../ui/SelectField';
import { fieldGridColumns } from '../../utils/layout';

export interface PostEditorFormProps {
  /** The existing post to edit, or `null` to create a new one. */
  post: Post | null;
  subjects: Subject[];
  /** Called when the user cancels (discard changes). */
  onCancel: () => void;
  /**
   * Called after a successful save. `createdPostId` is the new post's id in
   * the create flow (the caller may navigate to it), or `null` when editing.
   */
  onSuccess: (createdPostId: string | null) => void;
  /** Pre-fill the title field (create mode only). */
  defaultTitle?: string;
  /** Pre-fill the subject field (create mode only). */
  defaultSubjectId?: string;
  /** Pre-fill the content field (create mode only). */
  initialContent?: string;
  /** The user's layout column count (1–4) for the title/subject grid — the
   *  page passes `usePageLayout().columns`; defaults to 1 (stacked). */
  columns?: number;
  /**
   * The `<form>` element's id — lets a button rendered outside the form
   * (e.g. the page's top-bar 💾 icon, `type="submit" form={...}`) submit it.
   */
  formId?: string;
  /**
   * Hide this form's own bottom Cancel/Update row — set when the page hosts
   * those actions itself (e.g. `PostDetail`'s top-bar icon buttons).
   */
  hideActions?: boolean;
}

export default function PostEditorForm(props: PostEditorFormProps) {
  const initialContent = props.post ? getEditableText(props.post) : (props.initialContent ?? '');
  return (
    <MediaContentProvider initialContent={initialContent}>
      <PostEditorFormBody {...props} />
    </MediaContentProvider>
  );
}

function PostEditorFormBody({
  post,
  subjects,
  onCancel,
  onSuccess,
  defaultTitle,
  defaultSubjectId,
  columns = 1,
  formId,
  hideActions = false,
}: PostEditorFormProps) {
  const mediaManager = usePostMediaManager(post?.id ?? null);
  const form = usePostForm(post, subjects, mediaManager, onSuccess, defaultTitle, defaultSubjectId);
  // The markdown body lives in MediaContentContext (the single source of
  // truth shared with the media layer). We read it here and bind it to the
  // editor.
  const { content, setContent } = useMediaContent();

  const errorMessage = form.saveError;

  return (
    <form id={formId} className={styles.form} onSubmit={form.handleSave} noValidate>
      <div
        className={styles.fieldGrid}
        style={{ gridTemplateColumns: fieldGridColumns(columns, 2) }}
      >
        <TextField
          id="post-title"
          label="Title"
          required
          value={form.title}
          onChange={(v) => form.setTitle(v)}
          placeholder="Enter post title"
        />
        <SelectField
          id="post-subject"
          label="Subject"
          required
          value={form.subjectId}
          onChange={(v) => form.setSubjectId(v)}
          options={subjects.map((s) => ({ value: s.id, label: s.name }))}
          placeholder="Select a subject"
        />
      </div>
      <MarkdownEditor value={content} onChange={setContent} mediaManager={mediaManager} />
      {errorMessage && (
        <InlineBanner tone="error" message={errorMessage} onDismiss={form.clearErrors} />
      )}
      {/* The bottom action row — the canonical `ui/FormActions` row (secondary
          "Cancel" + primary Save); the local class adds only the host chrome
          (top divider + the sticky mobile bar). Skipped when the page hosts
          Cancel/Update itself (e.g. `PostDetail`'s top-bar icon buttons). */}
      {!hideActions && (
        <FormActions
          className={styles.actions}
          onCancel={onCancel}
          cancelDisabled={form.saving || form.mediaUploadLoading}
        >
          <Button
            type="submit"
            loading={form.mediaUploadLoading || form.saving}
            loadingLabel={form.mediaUploadLoading ? 'Uploading media...' : 'Saving...'}
            disabled={!form.canSave}
          >
            {form.isEditing ? 'Update' : 'Create'}
          </Button>
        </FormActions>
      )}
    </form>
  );
}

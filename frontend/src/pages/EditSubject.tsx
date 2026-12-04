/**
 * `/admin/subjects/new` — create a subject; `/admin/subjects/:id` — edit an
 * existing one (both admin-only routes).
 *
 * Thin presentational page: the load state + form state + save/delete flows
 * live in `useEditSubject`. Saving navigates back to the subjects list; the
 * back button returns to the previous page and drops any unsaved changes.
 * Mirrors the `QuizNew` (page) / `useQuizNew` (hook) split.
 */
import { useNavigate } from 'react-router-dom';
import styles from './EditSubject.module.css';
import { useEditSubject } from '../hooks/admin/useEditSubject';
import InlineBanner from '../components/ui/InlineBanner';
import ResourceState from '../components/ui/ResourceState';
import EmptyState from '../components/ui/EmptyState';
import PageHeader from '../components/ui/PageHeader';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import IconButton from '../components/ui/IconButton';
import ColorPicker from '../components/ui/ColorPicker';
import CheckboxField from '../components/ui/CheckboxField';
import Field from '../components/ui/Field';
import TextField from '../components/ui/TextField';
import TextAreaField from '../components/ui/TextAreaField';
import DeleteConfirm from '../components/ui/DeleteConfirm';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useBack } from '../hooks/core/useBack';

const LIST_PATH = '/admin/subjects';

export default function EditSubjectPage() {
  const navigate = useNavigate();
  const form = useEditSubject(() => navigate(LIST_PATH));
  // Shared layout preference — the page width follows the user's chosen column
  // count, so this reads at the same width as the other edit pages.
  const layout = usePageLayout();

  const goBack = useBack(LIST_PATH);

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title={form.isCreate ? 'New subject' : 'Edit subject'}
        onBack={goBack}
        backAriaLabel="Back (discards unsaved changes)"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
      >
        <IconButton
          icon="💾"
          label="Save"
          onClick={() => form.handleSave()}
          disabled={!form.canSave}
        />
        {!form.isCreate && (
          <IconButton
            icon="🗑️"
            label="Delete"
            onClick={form.requestDelete}
            disabled={form.deleteSaving}
          />
        )}
      </PageHeader>

      {form.loading ? (
        <ResourceState loading loadingText="Loading subject…" />
      ) : form.notFound || form.loadError ? (
        <EmptyState variant="notFound" message="Subject not found or could not be loaded." />
      ) : (
        <form className={styles.form} onSubmit={form.handleSave} noValidate>
          <TextField
            id="subject-name"
            label="Name"
            value={form.name}
            onChange={form.setName}
            placeholder="e.g. Biology"
            autoFocus
          />

          <TextAreaField
            id="subject-description"
            label="Description"
            labelAside="(optional)"
            value={form.description}
            onChange={form.setDescription}
            placeholder="A short description"
            rows={3}
          />

          <Field label="Color">
            <ColorPicker color={form.color} onColorChange={form.setColor} />
          </Field>

          <CheckboxField
            label="Parent subject (hidden from kids)"
            checked={form.parent}
            onChange={form.setParent}
          />

          {form.saveError && (
            <InlineBanner tone="error" message={form.saveError} onDismiss={form.clearErrors} />
          )}
        </form>
      )}

      {form.deleteError && (
        <InlineBanner tone="error" message={form.deleteError} onDismiss={form.dismissDeleteError} />
      )}

      {form.deleteTarget && (
        <DeleteConfirm
          entity="Subject"
          message={`Delete "${form.deleteTarget}"? Posts, occasions and errands under it keep their data but lose the link.`}
          onConfirm={form.handleConfirmDelete}
          onCancel={form.cancelDelete}
        />
      )}
    </div>
  );
}

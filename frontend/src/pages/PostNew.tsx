/**
 * Create a study post (route: `/posts/new`, EDITOR+).
 *
 * Page-based create flow — the shared `PostEditorForm` in the detail-page
 * shell (wide column, no modal), mirroring `/quiz/new`. All state and logic
 * (permission gate, the subject + habit-errand fetches, the habit-proof
 * defaults, and the post-create success flow) live in `usePostNewPage`; this
 * page is a thin view, mirroring `usePostDetailPage` → `PostDetail`.
 */
import styles from './PostNew.module.css';
import { usePostNewPage } from '../hooks/posts/usePostNewPage';
import PostEditorForm from '../components/post-editor/PostEditorForm';
import ResourceState from '../components/ui/ResourceState';
import PageHeader from '../components/ui/PageHeader';
import IconButton from '../components/ui/IconButton';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import { usePageLayout } from '../hooks/core/usePageLayout';

/**
 * The editor's `<form>` id (shared with `PostEditorForm`'s `formId` prop).
 * The top-bar 💾 is rendered OUTSIDE the form card, so it submits by id
 * (native `form` attribute) — the same wiring as `PostDetail`'s editor.
 */
const POST_NEW_FORM_ID = 'post-new-form';

export default function PostNew() {
  const {
    heading,
    editable,
    handleBack,
    subjects,
    loading,
    loadError,
    refetch,
    defaultTitle,
    defaultSubjectId,
    initialContent,
    handleSuccess,
  } = usePostNewPage();
  // Shared layout preference — the page width follows the user's chosen column
  // count, so this page reads at the same width as the list pages.
  const layout = usePageLayout();

  // The top-bar actions only make sense while the editor card itself is
  // shown (the 💾 submits the form by id, so the form must exist).
  const showForm = editable && !loading && !loadError;

  const header = (
    <PageHeader
      title={heading}
      layout="spread"
      onBack={handleBack}
      backAriaLabel="Back"
      leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
    >
      {showForm && (
        <>
          <IconButton icon="↩️" label="Cancel" onClick={handleBack} />
          {/* Submits the editor card's form by id (see POST_NEW_FORM_ID). */}
          <IconButton icon="💾" label="Create" type="submit" form={POST_NEW_FORM_ID} />
        </>
      )}
    </PageHeader>
  );

  if (!editable) {
    return (
      <div className={styles.container} style={layout.style}>
        {header}
        <p className={styles.notAllowed}>You don't have permission to create posts.</p>
      </div>
    );
  }

  return (
    <div className={styles.container} style={layout.style}>
      {header}
      {loading || loadError ? (
        <ResourceState
          loading={loading}
          error={loadError}
          onRetry={refetch}
          errorFallback="Failed to load"
        />
      ) : (
        <div className={`ui-card ${styles.card}`}>
          <PostEditorForm
            post={null}
            subjects={subjects}
            onCancel={handleBack}
            defaultTitle={defaultTitle}
            defaultSubjectId={defaultSubjectId}
            initialContent={initialContent}
            onSuccess={handleSuccess}
            columns={layout.columns}
            formId={POST_NEW_FORM_ID}
            hideActions
          />
        </div>
      )}
    </div>
  );
}

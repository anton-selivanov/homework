/**
 * View and edit a single study post (route: `/posts/:id`).
 *
 * Thin presentational page — the post fetch, the inline edit-mode toggle
 * (including the list page's `?edit=1` deep-link), the editor's subject
 * fetch, and the delete flow all live in the `usePostDetailPage` controller
 * hook, the same "page = view, hook = controller" shape as `ErrandDetail`
 * and `QuizDetail`.
 *
 * The post renders in a comfortable, full-width reading column. Editing
 * happens **inline on this page** (no modal): the ✏️ button (EDITOR+) toggles
 * the shared `PostEditorForm` into place.
 */
import { useParams } from 'react-router-dom';
import styles from './PostDetail.module.css';
import { usePostDetailPage } from '../hooks/posts/usePostDetailPage';
import MarkdownMediaRenderer from '../components/markdown/MarkdownMediaRenderer';
import PostEditorForm from '../components/post-editor/PostEditorForm';
import ResourceState from '../components/ui/ResourceState';
import EmptyState from '../components/ui/EmptyState';
import MetaRow from '../components/ui/MetaRow';
import PageHeader from '../components/ui/PageHeader';
import CopyLinkButton from '../components/ui/CopyLinkButton';
import IconButton from '../components/ui/IconButton';
import FavouriteButton from '../components/ui/FavouriteButton';
import SeederToggleButton from '../components/ui/SeederToggleButton';
import DeleteConfirm from '../components/ui/DeleteConfirm';
import InlineBanner from '../components/ui/InlineBanner';
import { getEditableText } from '../utils/postText';
import { formatLocalDate, formatLocalDateTime } from '../utils/timezone';
import { detailSplitColumns } from '../utils/layout';
import CommentSection from '../components/comments/CommentSection';
import DetailSplit from '../components/ui/DetailSplit';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useFavourite } from '../hooks/favourites/useFavourite';
import { useSeederToggle } from '../hooks/seeders/useSeederToggle';

/**
 * The editor's `<form>` id (shared with `PostEditorForm`'s `formId` prop).
 * The top-bar 💾 is rendered OUTSIDE the form card, so it submits by id
 * (native `form` attribute) instead of by nesting.
 */
const EDITOR_FORM_ID = 'post-editor-form';

export default function PostDetail() {
  const { id } = useParams<{ id: string }>();
  // The shared layout preference: the page width follows the user's chosen
  // column count (persisted to settings by the hook itself), so this page
  // reads at the same width as the list pages.
  const layout = usePageLayout();
  // Personal favourites (editors who enabled it): the ★ by the copy-link button.
  const { canFavourite, isFavourite, toggleFavourite } = useFavourite();
  // Admin 🌱 seeder toggle (an ADMIN with an active-editable seeder only): add / remove
  // this post to / from the active seeder (capturing its subject + author).
  const seederToggle = useSeederToggle('post');
  const {
    post,
    loading,
    loadError,
    refetch,
    editable,
    editing,
    openEditor,
    handleEditorCancel,
    handleEditorSuccess,
    subjects,
    deleteOpen,
    requestDelete,
    cancelDelete,
    handleConfirmDelete,
    deleting,
    deleteError,
    dismissDeleteError,
    handleBack,
  } = usePostDetailPage(id);

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        layout="detail"
        onBack={handleBack}
        backAriaLabel="Back"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
        title={post ? post.title : 'Post'}
      >
        {post && (
          <>
            <CopyLinkButton path={`/posts/${post.id}`} />
            {canFavourite && (
              <FavouriteButton
                isFavourite={isFavourite(post.id)}
                onToggle={() => toggleFavourite(post.id)}
              />
            )}
            {seederToggle.canToggle && (
              <SeederToggleButton
                isMember={seederToggle.isMember(post.title)}
                onToggle={() => void seederToggle.toggle(String(post.id), post.title)}
                seederName={seederToggle.seederName}
                disabled={seederToggle.busy}
              />
            )}
            {editable &&
              (editing ? (
                <>
                  <IconButton icon="↩️" label="Cancel" onClick={handleEditorCancel} />
                  {/* Submits the editor card's form by id (see EDITOR_FORM_ID). */}
                  <IconButton icon="💾" label="Update" type="submit" form={EDITOR_FORM_ID} />
                </>
              ) : (
                <>
                  <IconButton icon="✏️" label="Edit" onClick={openEditor} />
                  <IconButton
                    icon="🗑️"
                    label="Delete"
                    onClick={requestDelete}
                    disabled={deleting}
                  />
                </>
              ))}
          </>
        )}
      </PageHeader>

      {deleteError && (
        <InlineBanner tone="error" message={deleteError} onDismiss={dismissDeleteError} />
      )}

      {loading || loadError ? (
        <ResourceState
          loading={loading}
          error={loadError}
          onRetry={refetch}
          errorFallback="Failed to load post"
        />
      ) : post ? (
        editing ? (
          <div className={styles.editCard}>
            <PostEditorForm
              post={post}
              subjects={subjects}
              onCancel={handleEditorCancel}
              onSuccess={handleEditorSuccess}
              columns={layout.columns}
              formId={EDITOR_FORM_ID}
              hideActions
            />
          </div>
        ) : (
          <article className={styles.article}>
            {/* Main content + comments: stacked at 1 column, side by side
                (fluid main + 360px panel) at 2+ (`detailSplitColumns`). */}
            <DetailSplit
              active={layout.columns > 1}
              gap={28}
              gridTemplateColumns={detailSplitColumns(layout.columns)}
            >
              <div className={styles.main}>
                <div className={styles.content}>
                  <MarkdownMediaRenderer content={getEditableText(post)} lightbox />
                </div>

                <MetaRow>
                  <span>Author: {post.authorName ?? 'Unknown'}</span>
                  {post.subjectName && <span>Subject: {post.subjectName}</span>}
                  <span>Created: {formatLocalDate(post.createdAt)}</span>
                  {post.updatedAt && <span>Updated: {formatLocalDateTime(post.updatedAt)}</span>}
                </MetaRow>
              </div>

              <CommentSection
                parentKind="post"
                parentId={post.id}
                parentTitle={post.title}
                parentSubjectId={post.subjectId}
              />
            </DetailSplit>
          </article>
        )
      ) : (
        <EmptyState
          variant="notFound"
          message="That post was not found. It may have been deleted."
        />
      )}

      {post && (
        <DeleteConfirm
          open={deleteOpen}
          entity="Post"
          message={`Are you sure you want to delete "${post.title}"?`}
          onConfirm={handleConfirmDelete}
          onCancel={cancelDelete}
        />
      )}
    </div>
  );
}

/**
 * /errands/:id — view and edit a staff errand (EDITOR+).
 *
 * A thin presentational page over a single controller hook:
 * `useErrandDetailMode` (which composes `useErrandDetail` — load + the
 * task/delete/archive actions — and `useErrandForm` — the inline edit form
 * the `ErrandCreator` uses for create — plus the page's view/edit and sealed
 * preview mode state).
 *
 * All building blocks are shared so the surfaces can't drift: the edit form
 * is `errands/ErrandForm`, the kind body is `errands/ErrandKindContent`, the
 * top bar / meta badges are `errands/ErrandTopBar` / `errands/ErrandMetaBadges`,
 * the top-bar favourite cluster (★ + 🌱) is `errands/ErrandFavouriteControls`,
 * and the sealed view is `errands/SealedErrandView`.
 *
 * The page opens in **view mode** (read-only — like the sealed assignee view):
 * the ✏️ in the top bar switches to **edit mode** (the form appears, tasks
 * become manageable) and the button becomes 💾, which saves and returns to
 * view mode. The back button discards unsaved edits.
 */
import { useNavigate, useParams } from 'react-router-dom';
import styles from './ErrandDetail.module.css';
import { useErrandDetailMode } from '../hooks/errands/useErrandDetailMode';
import ErrandForm from '../components/errands/ErrandForm';
import ErrandKindContent from '../components/errands/ErrandKindContent';
import ErrandInfoBar from '../components/errands/ErrandInfoBar';
import SealedErrandView from '../components/errands/SealedErrandView';
import SealedPreviewBanner from '../components/errands/SealedPreviewBanner';
import ResourceState from '../components/ui/ResourceState';
import EmptyState from '../components/ui/EmptyState';
import InlineBanner from '../components/ui/InlineBanner';
import DeleteConfirm from '../components/ui/DeleteConfirm';
import Button from '../components/ui/Button';
import SubjectBadge from '../components/ui/SubjectBadge';
import IconButton from '../components/ui/IconButton';
import ErrandFavouriteControls from '../components/errands/ErrandFavouriteControls';
import ErrandTopBar from '../components/errands/ErrandTopBar';
import ErrandMetaBadges from '../components/errands/ErrandMetaBadges';
import MarkdownMediaRenderer from '../components/markdown/MarkdownMediaRenderer';
import CommentSection from '../components/comments/CommentSection';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import { MediaContentProvider } from '../context/MediaContentProvider';
import { usePostMediaManager } from '../hooks/posts/usePostMediaManager';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { detailSplitColumns } from '../utils/layout';
import DetailSplit from '../components/ui/DetailSplit';

/**
 * Route entry for `/errands/:id`. Re-mount the body per errand id: keying
 * `ErrandDetailBody` by `id` resets local mode state (edit mode / sealed
 * preview) on errand change without a `useEffect` — the codebase's
 * "no `useEffect` for derived state" rule.
 */
export default function ErrandDetail() {
  const { id } = useParams<{ id: string }>();
  // The description body + its media share `MediaContentContext` (the post
  // editor's ADR), so the whole detail body (view + inline edit form) runs
  // inside the provider. Keyed by `id` so it resets per errand.
  return (
    <MediaContentProvider key={id}>
      <ErrandDetailBody id={id} />
    </MediaContentProvider>
  );
}

function ErrandDetailBody({ id }: { id: string | undefined }) {
  const navigate = useNavigate();
  // An errand's id IS its `post` base-row id (joined inheritance), and it's the
  // same id as the route param — so the media manager targets the right media
  // row even before the errand loads (uploads, deletes and reload all key off it).
  const mediaManager = usePostMediaManager(id ?? null);
  const mode = useErrandDetailMode({ id, onNavigate: (path) => navigate(path), mediaManager });
  const {
    errand,
    loading,
    loadError,
    notFound,
    refetch,
    form,
    editing,
    setEditing,
    setPreviewSealed,
  } = mode;

  // Shared layout preference: the page width follows the user's chosen column
  // count (same width as the list pages); the select is handed to the top bar.
  const layout = usePageLayout();
  const layoutControl = <LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />;

  // Page chrome — one-off slots handed to the shared building blocks.
  const subjectBadge = (
    <SubjectBadge
      name={errand?.subjectName ?? '—'}
      color={mode.subjectColor}
      className={styles.subjectBadge}
    />
  );
  const previewToggle = mode.canPreviewSealed ? (
    <IconButton
      icon="👁"
      label={mode.previewSealed ? 'Exit assignee preview' : 'Preview what the assignee sees'}
      onClick={() => setPreviewSealed(!mode.previewSealed)}
    />
  ) : null;

  if (loading || loadError) {
    return (
      <div className={styles.container} style={layout.style}>
        <ResourceState
          loading={loading}
          error={loadError}
          onRetry={mode.refetch}
          errorFallback="Could not load errand"
          retryLabel="Retry"
        />
      </div>
    );
  }

  if (notFound || !errand) {
    return (
      <div className={styles.container} style={layout.style}>
        <EmptyState
          variant="notFound"
          message="Errand not found."
          action={<Button to="/errands">Go to errands</Button>}
        />
      </div>
    );
  }

  // The sealed view: the sealed assignee always, or the owner while previewing
  // what the assignee sees. The page hands in the slots it owns (back, the
  // subject badge, the preview toggle, the preview banner).
  if (mode.sealing) {
    return (
      <SealedErrandView
        errand={errand}
        sealedFor={mode.sealedFor}
        onBack={mode.handleBack}
        backLabel="Back (discards unsaved changes)"
        subjectBadge={subjectBadge}
        previewToggle={previewToggle}
        layoutStyle={layout.style}
        layoutControl={layoutControl}
        previewBanner={
          mode.ownerPreviewing ? (
            <SealedPreviewBanner
              sealedFor={mode.sealedFor}
              onExit={() => setPreviewSealed(false)}
            />
          ) : null
        }
        progressPercent={mode.progressPercent}
        progressLabel={mode.progressLabel}
        tasks={mode.tasks}
        onQuizSubmitted={() => refetch()}
      />
    );
  }
  return (
    <div className={styles.container} style={layout.style}>
      <div className={styles.header}>
        <ErrandTopBar
          onBack={mode.handleBack}
          backLabel="Back (discards unsaved changes)"
          title={errand.title}
          path={`/errands/${errand.id}`}
          editing={editing}
          canSave={form.canSave}
          saving={form.saving}
          onEdit={() => setEditing(true)}
          onSave={() => form.handleSave()}
          canArchive={mode.canArchive()}
          archiving={mode.archiving}
          archived={errand.archivedAt != null}
          onToggleArchive={() => void mode.toggleArchive()}
          onDelete={mode.requestDelete}
          previewToggle={previewToggle}
          layoutControl={layoutControl}
          favourite={<ErrandFavouriteControls errandId={errand.id} errandTitle={errand.title} />}
        />

        {mode.deleteError && (
          <InlineBanner
            tone="error"
            message={mode.deleteError}
            onDismiss={mode.dismissDeleteError}
          />
        )}
        {mode.archiveError && (
          <InlineBanner
            tone="error"
            message={mode.archiveError}
            onDismiss={mode.dismissArchiveError}
          />
        )}

        {/* Edit mode: the shared create/edit form (the same one ErrandCreator uses). */}
        {editing && <ErrandForm form={form} mediaManager={mediaManager} columns={layout.columns} />}

        <ErrandMetaBadges errand={errand} subject={subjectBadge} />
      </div>

      {/* Info bar + kind sections (main) with the comments beside them:
          stacked at 1 column, side by side (fluid main + 360px panel) at 2+
          (`detailSplitColumns`). */}
      <DetailSplit
        active={layout.columns > 1}
        gap={24}
        gridTemplateColumns={detailSplitColumns(layout.columns)}
      >
        <div className={styles.main}>
          <ErrandInfoBar
            dueAt={errand.dueAt ?? null}
            progressPercent={mode.progressPercent}
            progressLabel={mode.progressLabel}
            reportPostId={errand.reportPostId ?? null}
          />

          {/* View mode: description rendered as markdown (like the sealed view),
              placed between the progress/status bar and the kind section. */}
          {!editing && errand.description ? (
            <div className={styles.markdown}>
              <MarkdownMediaRenderer content={errand.description} />
            </div>
          ) : null}

          <ErrandKindContent
            errand={errand}
            editing={editing}
            tasks={mode.tasks}
            onQuizLinked={() => refetch()}
            onQuizSubmitted={() => refetch()}
          />
        </div>

        <CommentSection
          parentKind="errand"
          parentId={errand.id}
          parentTitle={errand.title}
          parentSubjectId={errand.subjectId}
        />
      </DetailSplit>

      <DeleteConfirm
        open={mode.deleteOpen}
        entity="Errand"
        message="Delete this errand and all of its tasks?"
        onConfirm={mode.handleConfirmDelete}
        onCancel={mode.cancelDelete}
      />
    </div>
  );
}

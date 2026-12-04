/**
 * Route entry point for the occasion detail view.
 *
 * A thin presentational view over the `useOccasionDetailPage` controller hook
 * (which owns the fetch, the back/edit navigation, and the delete flow) — the
 * same "page = view, hook = controller" shape as the post/errand/quiz detail
 * pages. The detail card itself is a presentational component in
 * `components/occasions/OccasionCard.tsx`.
 */
import styles from './OccasionDetail.module.css';
import { useOccasionDetailPage } from '../hooks/occasions/useOccasionDetailPage';
import OccasionCard from '../components/occasions/OccasionCard';
import IconButton from '../components/ui/IconButton';
import FavouriteButton from '../components/ui/FavouriteButton';
import SeederToggleButton from '../components/ui/SeederToggleButton';
import ResourceState from '../components/ui/ResourceState';
import PageHeader from '../components/ui/PageHeader';
import DeleteConfirm from '../components/ui/DeleteConfirm';
import InlineBanner from '../components/ui/InlineBanner';
import CopyLinkButton from '../components/ui/CopyLinkButton';
import CommentSection from '../components/comments/CommentSection';
import { detailSplitColumns } from '../utils/layout';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useFavourite } from '../hooks/favourites/useFavourite';
import { useSeederToggle } from '../hooks/seeders/useSeederToggle';
import DetailSplit from '../components/ui/DetailSplit';

export default function OccasionDetail() {
  const {
    occasion,
    loading,
    loadError,
    refetch,
    handleBack,
    handleEdit,
    deleteOpen,
    requestDelete,
    cancelDelete,
    handleConfirmDelete,
    deleting,
    deleteError,
    dismissDeleteError,
  } = useOccasionDetailPage();
  // Shared layout preference — the page width follows the user's chosen column
  // count, so this page reads at the same width as the list pages.
  const layout = usePageLayout();
  // Personal favourites (editors who enabled it): the ★ by the copy-link button.
  const { canFavourite, isFavourite, toggleFavourite } = useFavourite();
  // Admin 🌱 seeder toggle (ADMIN + active seeder only): add / remove this occasion to /
  // from the active seeder (capturing its subject).
  const seederToggle = useSeederToggle('occasion');

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        layout="detail"
        onBack={handleBack}
        backAriaLabel="Back to Schedule"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
        title={occasion ? occasion.title : 'Occasion'}
      >
        {occasion && (
          <>
            <CopyLinkButton path={`/schedule/occasion?occasionId=${occasion.id}`} />
            {canFavourite && (
              <FavouriteButton
                isFavourite={isFavourite(occasion.id)}
                onToggle={() => toggleFavourite(occasion.id)}
              />
            )}
            {seederToggle.canToggle && (
              <SeederToggleButton
                isMember={seederToggle.isMember(occasion.title)}
                onToggle={() => void seederToggle.toggle(String(occasion.id), occasion.title)}
                seederName={seederToggle.seederName}
                disabled={seederToggle.busy}
              />
            )}
            <IconButton icon="✏️" label="Edit" onClick={handleEdit} />
            <IconButton icon="🗑️" label="Delete" onClick={requestDelete} disabled={deleting} />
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
          errorFallback="Failed to load occasion"
        />
      ) : (
        // Main card + comments: stacked at 1 column, side by side (fluid main
        // + 360px panel) at 2+ (`detailSplitColumns`).
        <DetailSplit
          active={layout.columns > 1}
          gap={24}
          gridTemplateColumns={detailSplitColumns(layout.columns)}
        >
          <OccasionCard occasion={occasion} />
          {occasion && (
            <CommentSection
              parentKind="occasion"
              parentId={occasion.id}
              parentTitle={occasion.title}
              parentSubjectId={occasion.subjectId}
            />
          )}
        </DetailSplit>
      )}

      {occasion && (
        <DeleteConfirm
          open={deleteOpen}
          entity="Occasion"
          message={`Are you sure you want to delete "${occasion.title}"?`}
          onConfirm={handleConfirmDelete}
          onCancel={cancelDelete}
        />
      )}
    </div>
  );
}

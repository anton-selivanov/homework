import styles from './PostsList.module.css';
import EmptyState from '../components/ui/EmptyState';
import PostsControlPanel from '../components/posts/PostsControlPanel';
import PostCard from '../components/posts/PostCard';
import CardGrid from '../components/ui/CardGrid';
import ResourceState from '../components/ui/ResourceState';
import DeleteConfirm from '../components/ui/DeleteConfirm';
import InlineBanner from '../components/ui/InlineBanner';
import Fab from '../components/ui/Fab';
import { useNavigate } from 'react-router-dom';
import { usePostsPage } from '../hooks/posts/usePostsPage';
import { useFavourite } from '../hooks/favourites/useFavourite';
import { usePageLayout } from '../hooks/core/usePageLayout';

/**
 * Presentational component for the posts list (home) page.
 * Receives all state and callbacks via props (see `usePostsPage`).
 */
export default function PostsList() {
  const navigate = useNavigate();
  // The shared layout preference (Settings → layout columns): the column count
  // the feed renders at, the page max-width it implies, and the setter wired
  // to the panel's 1–4 select (persisted to settings by the hook itself).
  const layout = usePageLayout();
  // Personal favourites (editors who enabled it): drives the per-card "⋯" star.
  const { canFavourite, isFavourite, toggleFavourite } = useFavourite();
  const {
    selectedSubjectId,
    setSelectedSubjectId,
    showErrandReports,
    setShowErrandReports,
    showComments,
    setShowComments,
    deleteTarget,
    setDeleteTarget,
    deleteError,
    dismissError,
    handleConfirmDelete,
    subjects,
    posts,
    loading,
    error,
    refetch,
    hasMore,
    loadingMore,
    loadMore,
    canEdit,
    isMobile,
  } = usePostsPage();
  if (loading || error) {
    return (
      <ResourceState
        loading={loading}
        error={error}
        onRetry={refetch}
        errorFallback="Failed to load posts"
      />
    );
  }

  // The card list — rendered the same way in both layout modes, so the two
  // branches below only differ in the wrapper (masonry vs. single column).
  const postCards = posts.map((post) => (
    <PostCard
      key={post.id}
      post={post}
      canEdit={canEdit}
      canFavourite={canFavourite}
      isFavourite={isFavourite(post.id)}
      onToggleFavourite={() => toggleFavourite(post.id)}
      onOpen={() => navigate(`/posts/${post.id}`)}
      onEdit={() => navigate(`/posts/${post.id}?edit=1`)}
      onDelete={() => setDeleteTarget(post)}
    />
  ));

  return (
    <>
      <PostsControlPanel
        selectedSubjectId={selectedSubjectId}
        layoutColumns={layout.columns}
        layoutStyle={layout.style}
        canEdit={canEdit}
        subjects={subjects}
        showErrandReports={showErrandReports}
        showComments={showComments}
        onSubjectFilterChange={setSelectedSubjectId}
        onLayoutColumnsChange={layout.setColumns}
        onShowErrandReportsChange={setShowErrandReports}
        onShowCommentsChange={setShowComments}
        onCreatePost={() => navigate('/posts/new')}
      />
      {deleteError && <InlineBanner tone="error" message={deleteError} onDismiss={dismissError} />}
      <div className={styles.grid} style={layout.style}>
        <CardGrid
          columns={layout.columns}
          gap={16}
          empty={
            posts.length === 0 && (
              <EmptyState
                icon={'\u{1F4DA}'}
                message="No posts available. Create your first post!"
              />
            )
          }
          hasMore={posts.length > 0 && hasMore}
          loadingMore={loadingMore}
          onLoadMore={loadMore}
        >
          {postCards}
        </CardGrid>
      </div>
      {canEdit && isMobile && <Fab label="Post" icon="+" onClick={() => navigate('/posts/new')} />}
      {deleteTarget && (
        <DeleteConfirm
          entity="Post"
          message={`Are you sure you want to delete "${deleteTarget.title}"?`}
          onConfirm={handleConfirmDelete}
          onCancel={() => setDeleteTarget(null)}
        />
      )}
    </>
  );
}

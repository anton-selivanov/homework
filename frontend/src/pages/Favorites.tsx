/**
 * Favorites page (`/favorites`) — the viewer's starred posts, occasions and
 * errands, mixed together in one list, for "easier search".
 *
 * Thin presentational page: state + data live in `useFavouritesPage` (the same
 * "page = view, hook = controller" shape as `PostsList`). Reached only through
 * the "Favourites" nav item, which is shown only to editors who have enabled
 * the feature in their settings, so the page can assume the feature is on.
 *
 * Everything starred renders as one grid (no per-kind sections): posts keep the
 * richer `PostCard`; occasion and errand items use the shared `FavouriteLinkCard`
 * (title + one-line meta + a star to remove the favourite).
 */
import { Link, useNavigate } from 'react-router-dom';
import styles from './Favorites.module.css';
import EmptyState from '../components/ui/EmptyState';
import PostCard from '../components/posts/PostCard';
import CardGrid from '../components/ui/CardGrid';
import ResourceState from '../components/ui/ResourceState';
import PageHeader from '../components/ui/PageHeader';
import { useFavouritesPage } from '../hooks/favourites/useFavouritesPage';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { formatLocalDate } from '../utils/timezone';
import { entityPath } from '../utils/entityNav';
import type { Errand, Occasion } from '../types';

/** One-line meta under an occasion card's title. */
function formatOccasionMeta(o: Occasion): string {
  const parts: string[] = [];
  if (o.startAt) parts.push(formatLocalDate(o.startAt));
  if (o.endAt && o.endAt !== o.startAt) parts.push(`– ${formatLocalDate(o.endAt)}`);
  if (o.location) parts.push(o.location);
  return parts.length > 0 ? parts.join(' · ') : '—';
}

/** One-line meta under an errand card's title. */
function formatErrandMeta(e: Errand): string {
  const parts: string[] = [e.kind];
  if (e.dueAt) parts.push(`Due ${formatLocalDate(e.dueAt)}`);
  if (e.assigneeName) parts.push(e.assigneeName);
  return parts.join(' · ');
}

interface FavouriteLinkCardProps {
  to: string;
  title: string;
  meta: string;
  description?: string;
  canFavourite: boolean;
  onUnfavourite: () => void;
}

/**
 * A linked card for a starred occasion / errand. The whole card opens the entity's
 * detail page; the star (editors with the feature on) removes it from favourites
 * without navigating (matches how a starred PostCard offers "Unfavor").
 */
function FavouriteLinkCard({
  to,
  title,
  meta,
  description,
  canFavourite,
  onUnfavourite,
}: FavouriteLinkCardProps) {
  return (
    <Link to={to} className={styles.entityCard}>
      <div className={styles.entityCardHeader}>
        <h3 className={styles.entityCardTitle}>{title}</h3>
        {canFavourite && (
          <button
            type="button"
            className={styles.starBtn}
            title="Remove from favourites"
            aria-label="Remove from favourites"
            onClick={(e) => {
              e.preventDefault();
              e.stopPropagation();
              onUnfavourite();
            }}
          >
            {'\u{2B50}\uFE0E'}
          </button>
        )}
      </div>
      <p className={styles.entityCardMeta}>{meta}</p>
      {description ? <p className={styles.entityCardDesc}>{description}</p> : null}
    </Link>
  );
}

export default function FavoritesPage() {
  const navigate = useNavigate();
  // Shared layout preference: the column count + page width (persisted by the hook).
  const layout = usePageLayout();
  const {
    items,
    loading,
    error,
    refetch,
    hasMore,
    loadingMore,
    loadMore,
    canEdit,
    canFavourite,
    unfavourite,
  } = useFavouritesPage();

  if (loading || error) {
    return (
      <ResourceState
        loading={loading}
        error={error}
        onRetry={refetch}
        errorFallback="Failed to load favourites"
      />
    );
  }

  if (items.length === 0) {
    return (
      <div className={styles.grid} style={layout.style}>
        <PageHeader title="Favorites" layout="list" />
        <EmptyState
          icon={'\u2B50'}
          message="No favourites yet. Star a post, occasion or errand from its detail or edit page."
        />
      </div>
    );
  }

  // One card per starred item, whatever its kind. Posts keep PostCard; occasions
  // and errands use the shared link card. Every card is already a favourite, so
  // its star reads "filled" and clicking it removes the favourite.
  const cards = items.map((item) => {
    if (item.kind === 'post') {
      const { post } = item;
      return (
        <PostCard
          key={`post-${post.id}`}
          post={post}
          canEdit={canEdit}
          canFavourite={canFavourite}
          isFavourite
          onToggleFavourite={() => unfavourite(item)}
          onOpen={() => navigate(`/posts/${post.id}`)}
          onEdit={() => navigate(`/posts/${post.id}?edit=1`)}
        />
      );
    }
    if (item.kind === 'occasion') {
      const o = item.occasion;
      return (
        <FavouriteLinkCard
          key={`occasion-${o.id}`}
          to={entityPath('occasion', o.id)}
          title={o.title}
          meta={formatOccasionMeta(o)}
          description={o.description}
          canFavourite={canFavourite}
          onUnfavourite={() => unfavourite(item)}
        />
      );
    }
    const e = item.errand;
    return (
      <FavouriteLinkCard
        key={`errand-${e.id}`}
        to={entityPath('errand', e.id)}
        title={e.title}
        meta={formatErrandMeta(e)}
        description={e.description}
        canFavourite={canFavourite}
        onUnfavourite={() => unfavourite(item)}
      />
    );
  });

  return (
    <div className={styles.grid} style={layout.style}>
      <PageHeader title="Favorites" layout="list" />
      <CardGrid
        columns={layout.columns}
        gap={16}
        hasMore={cards.length > 0 && hasMore}
        loadingMore={loadingMore}
        onLoadMore={loadMore}
      >
        {cards}
      </CardGrid>
    </div>
  );
}

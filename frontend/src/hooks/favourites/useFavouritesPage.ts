/**
 * Controller hook for the Favourites page (`/favourites`).
 *
 * Shows the viewer's starred posts, occasions and errands: it calls the paged
 * `GET /favourites` endpoint (the backend resolves each starred id against all
 * three domains and returns the visible ones in starred order) and accumulates
 * pages via `usePagedResource` for infinite scroll.
 *
 * Favouriting itself is delegated to `useFavourite()` (the shared, consolidated
 * `favouriteIds` list) so this page and every star button share one source of
 * truth for the starred set and the editor+enabled gate.
 */
import { useCallback } from 'react';
import { favourites as favouritesApi } from '../../api/favourites';
import type { FavouriteItemResponse, Post, Occasion, Errand } from '../../types';
import { useUser } from '../../context/UserContext';
import { useSettings } from '../../context/SettingsContext';
import { canEdit } from '../../domain/permissions';
import { usePagedResource } from '../core/usePagedResource';
import { useFavourite } from './useFavourite';

/** One starred item, whatever its kind (discriminated by `kind`). */
export type FavouriteItem =
  | { kind: 'post'; post: Post }
  | { kind: 'occasion'; occasion: Occasion }
  | { kind: 'errand'; errand: Errand };

/** Map the wire DTO to the UI-facing discriminated union (drops the null slots). */
function toItem(dto: FavouriteItemResponse): FavouriteItem {
  if (dto.kind === 'post' && dto.post) return { kind: 'post', post: dto.post };
  if (dto.kind === 'occasion' && dto.occasion) return { kind: 'occasion', occasion: dto.occasion };
  if (dto.kind === 'errand' && dto.errand) return { kind: 'errand', errand: dto.errand };
  throw new Error(`Favourite item of kind "${dto.kind}" is missing its payload`);
}

export interface UseFavouritesPageReturn {
  /** The viewer's starred items loaded so far, in starred order. */
  items: FavouriteItem[];
  loading: boolean;
  error: Error | null;
  refetch: () => void;
  /** Infinite scroll: more starred items exist beyond the loaded pages. */
  hasMore: boolean;
  /** Infinite scroll: a page load is in flight. */
  loadingMore: boolean;
  /** Infinite scroll: append the next page (no-op unless `hasMore`). */
  loadMore: () => void;
  /** Whether the current user may edit (drives the post card's "Edit" action). */
  canEdit: boolean;
  /** Whether the current user may star (editor + "Enable favourites" on). */
  canFavourite: boolean;
  /** Remove an item from favourites and persist the consolidated list. */
  unfavourite: (item: FavouriteItem) => Promise<void>;
}

export function useFavouritesPage(): UseFavouritesPageReturn {
  const { role } = useUser();
  const { settings } = useSettings();

  // The single shared source of truth for the starred set + the editor gate.
  const { canFavourite, toggleFavourite } = useFavourite();

  // Server-paged list (infinite scroll): the viewer's visible starred items
  // across all three domains in starred order.
  const { items, loading, error, refetch, hasMore, loadingMore, loadMore } = usePagedResource(
    (page, size) => favouritesApi.getFavourites(page, size),
    [],
    { pageSize: settings.pageSize ?? 10 },
  );

  const mapped = items.map(toItem);

  const unfavourite = useCallback(
    (item: FavouriteItem): Promise<void> => {
      const id =
        item.kind === 'post'
          ? item.post.id
          : item.kind === 'occasion'
            ? item.occasion.id
            : item.errand.id;
      return toggleFavourite(id);
    },
    [toggleFavourite],
  );

  return {
    items: mapped,
    loading,
    error,
    refetch,
    hasMore,
    loadingMore,
    loadMore,
    canEdit: canEdit(role),
    canFavourite,
    unfavourite,
  };
}

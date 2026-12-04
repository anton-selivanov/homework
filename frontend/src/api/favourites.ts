// Favourites domain: the viewer's starred posts, occasions and errands (mixed, paged).
//
// Routes through the shared `request()` helper (api/http) like the other modules.
import type { FavouriteItemResponse, PagedResponse } from '../types';
import { request } from './http';

export const favourites = {
  /**
   * GET /favourites — the viewer's starred items (posts, occasions and errands)
   * in the order they were starred, paged for infinite scroll. Starred ids whose
   * item was deleted or is not visible to this viewer are dropped; the errand
   * portion is empty for non-staff (not an error).
   * @param page the 0-based page (default 0).
   * @param size the page size (default 10, max 100).
   */
  getFavourites: (page = 0, size = 10): Promise<PagedResponse<FavouriteItemResponse>> =>
    request<PagedResponse<FavouriteItemResponse>>(`/favourites?page=${page}&size=${size}`),
};

// Search domain: cross-domain text search over posts, errands and occasions.
import type { SearchResponse, SearchType } from '../types';
import { request } from './http';

/** Options for the paged cross-domain search (all optional). */
export interface SearchQueryOptions {
  /** Domains to search (omitted = all three). */
  types?: SearchType[];
  /** Include the caller's own errand auto-reports in the post results. */
  includeErrandReports?: boolean;
  /** Include comment posts in the post results. */
  includeComments?: boolean;
  /** The 0-based page (per domain; shared cursor across sections). */
  page?: number;
  /** The page size (per domain, 1–100). */
  size?: number;
}

export const search = {
  /**
   * GET /search?q=... case-insensitive multi-word search over the caller's visible posts,
   * errands (staff only) and occasions. A blank query returns an empty result. Each
   * domain's matches are paged independently (a shared `page` / `size` cursor).
   * @param q the search text (matched against title and body).
   * @param options the search options (types, report/comment inclusion, page, size).
   */
  query: (q: string, options: SearchQueryOptions = {}): Promise<SearchResponse> => {
    const params = new URLSearchParams();
    params.set('q', q.trim());
    if (options.types && options.types.length > 0) params.set('types', options.types.join(','));
    if (options.includeErrandReports) params.set('includeErrandReports', 'true');
    if (options.includeComments) params.set('includeComments', 'true');
    if (options.page != null) params.set('page', String(options.page));
    if (options.size != null) params.set('size', String(options.size));
    return request<SearchResponse>(`/search?${params.toString()}`);
  },
};

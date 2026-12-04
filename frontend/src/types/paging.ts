// internal — re-exported via types/index.ts. Import from `../types`, not this file directly.

/**
 * A page of a list resource (backend: `dto/paging.PagedResponse`). The items for
 * one page plus the paging metadata a client needs to keep scrolling. The backend
 * windows the final ordered list in memory, so `page`/`size` here are the values
 * the server actually applied (clamped to 0-based / 1..100).
 */
export interface PagedResponse<T> {
  /** The items for this page (may be empty when `page` is past the end). */
  items: T[];
  /** The 0-based page actually served. */
  page: number;
  /** The page size actually applied (1–100). */
  size: number;
  /** The total number of matching items. */
  total: number;
  /** Whether a next page exists — the infinite-scroll stop condition. */
  hasMore: boolean;
}

/**
 * One paged section of a grouped (multi-domain) result (backend:
 * `dto/paging.PagedSection`): a domain's page plus whether that domain has a next
 * page. A client advances all sections with one shared page cursor; an exhausted
 * section simply reports `hasMore: false` while the others keep going.
 */
export interface PagedSection<T> {
  items: T[];
  hasMore: boolean;
}

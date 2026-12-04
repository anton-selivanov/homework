// Product domain: read access to the 5-table model's product rows
// (refactor plan step 5.3 — the re-point target for the legacy post/occasion/
// subject/quiz reads). Reads only; writes still travel the legacy endpoints
// (the backend mirrors them into `product`).
import type { PagedResponse, Product } from '../types';
import { request, requestOptional } from './http';

export const products = {
  /**
   * GET /product — list products (paged), newest first.
   * @param kind when provided, only products whose kinds list contains this id are
   *   returned (e.g. `"post"`, `"occasion"`, `"question"`); an unknown kind is a 400.
   * @param subjectId when provided (a legacy subject id), only products filed under
   *   that subject are returned; needs a `kind` (an unmapped subject returns an empty
   *   list — the legacy subject-list parity).
   * @param page the 0-based page (default 0).
   * @param size the page size (default 10, max 100).
   * @param plain the plain-post scope (default false): when true, rows that are an
   *   errand's post base are excluded, so the `kind=post` feed never surfaces errands
   *   as posts (the legacy post-list parity). The raw read (default) keeps them — the
   *   errand pages read their bases through it.
   * @returns the page of products (items + paging metadata for infinite scroll).
   */
  getProducts: (
    kind?: string,
    subjectId?: string,
    page = 0,
    size = 10,
    plain = false,
  ): Promise<PagedResponse<Product>> => {
    const params = new URLSearchParams();
    if (kind) params.set('kind', kind);
    if (subjectId != null) params.set('subjectId', String(subjectId));
    if (plain) params.set('plain', 'true');
    params.set('page', String(page));
    params.set('size', String(size));
    return request<PagedResponse<Product>>(`/product?${params.toString()}`);
  },

  /**
   * GET /product/:id — fetch a single product.
   * Resolves `undefined` when the product does not exist (404); throws `ApiError`
   * for any other failure (same "fetch-by-id" contract as the other modules).
   * @param id the product UUID.
   * @returns the matching product, or `undefined` if it does not exist.
   */
  getProductById: (id: string): Promise<Product | undefined> =>
    requestOptional<Product>(`/product/${id}`),

  /**
   * GET /product/comments?parentKind=…&parentId=… — the comment section's read
   * (refactor plan step 5.3, the comment slice): the post rows that comment on the
   * parent entity — the top-level comments plus their nested replies — oldest first
   * (the legacy comment-read parity). `parentKind` is "post" | "errand" | "occasion";
   * `parentId` is the parent's legacy id (an unmapped parent returns an empty page).
   * The read self-heals the mirror, so comments written through the legacy posts
   * endpoints (still the write path) are picked up on the next fetch.
   * @param parentKind the parent entity's kind.
   * @param parentId the parent's legacy id.
   * @param page the 0-based page (default 0).
   * @param size the page size (default 10, max 100).
   * @returns the page of comment rows (items + paging metadata).
   */
  getComments: (
    parentKind: string,
    parentId: string,
    page = 0,
    size = 10,
  ): Promise<PagedResponse<Product>> => {
    const params = new URLSearchParams();
    params.set('parentKind', parentKind);
    params.set('parentId', String(parentId));
    params.set('page', String(page));
    params.set('size', String(size));
    return request<PagedResponse<Product>>(`/product/comments?${params.toString()}`);
  },

  /**
   * GET /product/legacy/:id?kind=… — fetch a single product by its legacy source id
   * (the read-side inverse of the response's `legacyId` bridge — the detail/edit
   * pages still navigate by legacy ids). `kind` selects the row: post and occasion
   * share the legacy post table, so a row whose kinds lack the kind is a 404.
   * Resolves `undefined` when the legacy id is unmapped (404); throws `ApiError` for
   * any other failure (same "fetch-by-id" contract as the other modules).
   * @param legacyId the legacy source id to resolve.
   * @param kind the kind the legacy row is (e.g. `"occasion"`, `"post"`).
   */
  getProductByLegacyId: (legacyId: string, kind: string): Promise<Product | undefined> =>
    requestOptional<Product>(`/product/legacy/${legacyId}?kind=${kind}`),
};

// Occasions domain: CRUD for schedule events.
import type { Occasion, OccasionInput, PagedResponse } from '../types';
import { request, requestOptional } from './http';

/** Options for the paged occasion list (all optional). */
export interface OccasionListOptions {
  /** Only occasions whose window overlaps this instant (ISO-8601); omitted = open. */
  from?: string;
  /** Only occasions whose window overlaps this instant (ISO-8601); omitted = open. */
  to?: string;
  /** The 0-based page (default 0). */
  page?: number;
  /** The page size (default 10, max 100). */
  size?: number;
}

export const occasion = {
  /**
   * GET /occasion — list occasions (schedule events), paged. Optionally
   * restricted to those whose window (startAt..endAt) overlaps `[from, to]`
   * (the weekly calendar passes one week's window); ordered by startAt.
   * @param options the list options (all optional).
   * @returns the page of occasions (items + paging metadata).
   */
  getOccasions: (options: OccasionListOptions = {}): Promise<PagedResponse<Occasion>> => {
    const params = new URLSearchParams();
    if (options.from) params.set('from', options.from);
    if (options.to) params.set('to', options.to);
    if (options.page != null) params.set('page', String(options.page));
    if (options.size != null) params.set('size', String(options.size));
    const qs = params.toString();
    return request<PagedResponse<Occasion>>(qs ? `/occasion?${qs}` : '/occasion');
  },

  /**
   * GET /occasion/:id — fetch a single occasion.
   * Resolves `undefined` when the occasion does not exist (404); throws
   * `ApiError` for any other failure (same "fetch-by-id" contract as the other
   * modules).
   * @param id the occasion id.
   * @returns the matching occasion, or `undefined` if it does not exist.
   */
  getOccasionById: (id: string): Promise<Occasion | undefined> =>
    requestOptional<Occasion>(`/occasion/${id}`),

  /**
   * POST /occasion — create a new occasion (EDITOR+).
   * @param input the occasion payload.
   * @returns the created occasion.
   */
  createOccasion: (input: OccasionInput): Promise<Occasion> =>
    request<Occasion>('/occasion', {
      method: 'POST',
      body: JSON.stringify(input),
    }),

  /**
   * PUT /occasion/:id — update an existing occasion (EDITOR+).
   * @param id the occasion id.
   * @param input the updated occasion payload.
   * @returns the updated occasion.
   */
  updateOccasion: (id: string, input: OccasionInput): Promise<Occasion> =>
    request<Occasion>(`/occasion/${id}`, {
      method: 'PUT',
      body: JSON.stringify(input),
    }),

  /**
   * DELETE /occasion/:id — delete an occasion (EDITOR+).
   * @param id the occasion id.
   */
  deleteOccasion: (id: string): Promise<void> =>
    request<void>(`/occasion/${id}`, { method: 'DELETE' }),
};

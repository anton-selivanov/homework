// Record domain: read access to the 5-table model's autofact rows
// (refactor plan step 5.3 — the re-point target for the legacy progress reads).
// Staff-only, like the progress reads they sit next to; reads only — records are
// append-only (P6) and the recorders stay server-side.
import type { PagedResponse, RecordRow } from '../types';
import { request, requestOptional } from './http';

export const records = {
  /**
   * GET /record — list records (paged), most recent first.
   * @param event when provided, only records with this fact name are returned
   *   (e.g. `"score"`, `"submission"`, `"completion"`).
   * @param actor when provided, only the records acted on by that person are returned.
   * @param page the 0-based page (default 0).
   * @param size the page size (default 10, max 100).
   * @param assignment when provided (a refactor plan step 5.3, slice 6 read — the errand
   *   detail), only the records whose `details.assignmentId` names that assignment are
   *   returned (the fact's thing-edge is data, D9/P6).
   * @returns the page of records (items + paging metadata).
   */
  getRecords: (
    event?: string,
    actor?: number,
    page = 0,
    size = 10,
    assignment?: string,
  ): Promise<PagedResponse<RecordRow>> => {
    const params = new URLSearchParams();
    if (event) params.set('event', event);
    if (actor !== undefined) params.set('actor', String(actor));
    if (assignment) params.set('assignment', assignment);
    params.set('page', String(page));
    params.set('size', String(size));
    return request<PagedResponse<RecordRow>>(`/record?${params.toString()}`);
  },

  /**
   * GET /record/:id — fetch a single record.
   * Resolves `undefined` when it does not exist (404); throws `ApiError` otherwise.
   * @param id the record UUID.
   * @returns the matching record, or `undefined` if it does not exist.
   */
  getRecordById: (id: string): Promise<RecordRow | undefined> =>
    requestOptional<RecordRow>(`/record/${id}`),
};

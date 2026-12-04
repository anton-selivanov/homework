// Assignment domain: read access to the 5-table model's ticket rows
// (refactor plan step 5.3 — the re-point target for the legacy errand reads).
// Staff-only, like the errands they replace; reads only — the errand write path
// (and its mirror) still travels the legacy endpoints.
import type { Assignment, PagedResponse } from '../types';
import { request, requestOptional } from './http';

export const assignments = {
  /**
   * GET /assignment — list assignments (paged), newest first.
   * @param kind when provided, only assignments whose kinds list contains this id
   *   are returned (e.g. `"habit"`, `"quiz-take"`, `"task-do"`).
   * @param assignee when provided, only the tickets held by that person are returned.
   * @param page the 0-based page (default 0).
   * @param size the page size (default 10, max 100).
   * @returns the page of assignments (items + paging metadata).
   */
  getAssignments: (
    kind?: string,
    assignee?: number,
    page = 0,
    size = 10,
  ): Promise<PagedResponse<Assignment>> => {
    const params = new URLSearchParams();
    if (kind) params.set('kind', kind);
    if (assignee !== undefined) params.set('assignee', String(assignee));
    params.set('page', String(page));
    params.set('size', String(size));
    return request<PagedResponse<Assignment>>(`/assignment?${params.toString()}`);
  },

  /**
   * GET /assignment/:id — fetch a single assignment.
   * Resolves `undefined` when it does not exist (404); throws `ApiError` otherwise.
   * @param id the assignment UUID.
   * @returns the matching assignment, or `undefined` if it does not exist.
   */
  getAssignmentById: (id: string): Promise<Assignment | undefined> =>
    requestOptional<Assignment>(`/assignment/${id}`),

  /**
   * GET /assignment/legacy/:legacyId — fetch a single assignment by its legacy errand
   * id (refactor plan step 5.3, slice 6 — the detail read: the route still carries the
   * legacy id the running app navigates and writes by). The backend resolves the stable
   * assignment id through the id bridge and stamps the legacy id back on the response.
   * Resolves `undefined` when the legacy id is unmapped (404); throws `ApiError`
   * otherwise (same "fetch-by-id" contract as the other modules).
   * @param legacyId the legacy errand id.
   * @returns the matching assignment, or `undefined` if no assignment maps to it.
   */
  getAssignmentByLegacyId: (legacyId: string): Promise<Assignment | undefined> =>
    requestOptional<Assignment>(`/assignment/legacy/${legacyId}`),
};

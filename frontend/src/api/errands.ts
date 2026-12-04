// Errands domain: list / create / read for staff errands (SIMPLE / QUIZ / HABIT).
//
// Routes through the shared `request()` helper (api/http) so the JWT is attached
// from the session and failures surface as `ApiError` carrying the server's
// message + HTTP status — rather than a generic client-side string.
import type { Errand, ErrandCreatePayload, ErrandUpdatePayload, PagedResponse } from '../types';
import { request, requestOptional } from './http';

/** Options for the paged errand list (all optional). */
export interface ErrandListOptions {
  /** Owner (author) id filter. */
  ownerId?: number;
  /** Assignee id filter. */
  assigneeId?: number;
  /** true = archived only; false = active only; omitted = both. */
  archived?: boolean;
  /** "dueDate" = due date ascending (no due date last); omitted = newest first. */
  sort?: 'dueDate' | 'newest';
  /** The 0-based page (default 0). */
  page?: number;
  /** The page size (default 10, max 100). */
  size?: number;
}

export const errands = {
  /**
   * GET /errand — list errands (paged). Filtering, sorting and paging happen
   * server-side: `ownerId` / `assigneeId` / `archived` / `sort=dueDate` narrow
   * and order the result, `page` / `size` window it for infinite scroll.
   * @param options the list options (all optional).
   * @returns the page of errands (items + paging metadata).
   */
  getErrands: (options: ErrandListOptions = {}): Promise<PagedResponse<Errand>> => {
    const params = new URLSearchParams();
    if (options.ownerId != null) params.set('ownerId', String(options.ownerId));
    if (options.assigneeId != null) params.set('assigneeId', String(options.assigneeId));
    if (options.archived != null) params.set('archived', String(options.archived));
    if (options.sort) params.set('sort', options.sort);
    if (options.page != null) params.set('page', String(options.page));
    if (options.size != null) params.set('size', String(options.size));
    const qs = params.toString();
    return request<PagedResponse<Errand>>(qs ? `/errand?${qs}` : '/errand');
  },

  /**
   * POST /errand — create an errand (EDITOR+). Owner/creator default to the
   * authenticated user; kind-specific setup (tasks, quiz, habit) is configured
   * afterwards via the dedicated sub-endpoints.
   * @param payload the shared core fields (title, description, kind, isRecurring).
   * @returns the created errand.
   */
  createErrand: (payload: ErrandCreatePayload): Promise<Errand> =>
    request<Errand>('/errand', { method: 'POST', body: JSON.stringify(payload) }),

  /**
   * PUT /errand/:id — update an errand's core fields (EDITOR+). Kind is
   * immutable after creation; only the supplied fields change (partial update).
   * @param id the errand id.
   * @param payload the fields to change (title, description).
   * @returns the updated errand.
   */
  updateErrand: (id: string, payload: ErrandUpdatePayload): Promise<Errand> =>
    request<Errand>(`/errand/${id}`, { method: 'PUT', body: JSON.stringify(payload) }),

  /**
   * GET /errand/:id — fetch a single errand with its kind-specific payload.
   * @param id the errand id.
   * @returns the errand, or `undefined` when it does not exist (404).
   */
  getErrandById: (id: string): Promise<Errand | undefined> =>
    requestOptional<Errand>(`/errand/${id}`),

  /**
   * DELETE /errand/:id — delete an errand and all its child rows (EDITOR+).
   * @param id the errand id.
   */
  deleteErrand: (id: string): Promise<void> => request<void>(`/errand/${id}`, { method: 'DELETE' }),

  /**
   * POST /errand/:id/archive — archive the errand's current instance (owner/ADMIN
   * only, 403 otherwise). A recurring errand advances to its next due date (stays
   * visible); a non-recurring one is hidden from the default list (re-shown under
   * the Archived filter).
   * @param id the errand id.
   * @returns the updated errand (current instance archived).
   */
  archiveErrand: (id: string): Promise<Errand> =>
    request<Errand>(`/errand/${id}/archive`, { method: 'POST' }),

  /**
   * POST /errand/:id/unarchive — make a hidden (archived) non-recurring errand
   * visible again. Owner or ADMIN only (403 otherwise).
   * @param id the errand id.
   * @returns the updated errand (visible again).
   */
  unarchiveErrand: (id: string): Promise<Errand> =>
    request<Errand>(`/errand/${id}/unarchive`, { method: 'POST' }),

  /**
   * POST /errand/:id/task — append a checklist task to a SIMPLE errand (EDITOR+).
   * @param id the errand id.
   * @param text the task text.
   * @param weight optional weight (>= 1) — the task's share of the errand's progress;
   *   omitted/1 = equal weight.
   * @returns the updated errand (with the new task).
   */
  addTask: (id: string, text: string, weight?: number): Promise<Errand> =>
    request<Errand>(`/errand/${id}/task`, {
      method: 'POST',
      body: JSON.stringify(weight != null && weight > 0 ? { text, weight } : { text }),
    }),

  /**
   * PUT /errand/:id/task/:taskId — partial-update a task (EDITOR+): the done flag and/or
   * the weight.
   * @param id the errand id.
   * @param taskId the task id.
   * @param patch the fields to change (at least one).
   * @returns the updated errand.
   */
  toggleTask: (
    id: string,
    taskId: string,
    patch: { done?: boolean; weight?: number },
  ): Promise<Errand> =>
    request<Errand>(`/errand/${id}/task/${taskId}`, { method: 'PUT', body: JSON.stringify(patch) }),

  /**
   * PUT /errand/:id/task/:taskId/proof — link an existing post as the task's proof
   * (EDITOR+). The server 404s if the post is missing.
   * @param id the errand id.
   * @param taskId the task id.
   * @param postId the post to link as proof.
   * @returns the updated errand.
   */
  linkTaskProof: (id: string, taskId: string, postId: string): Promise<Errand> =>
    request<Errand>(`/errand/${id}/task/${taskId}/proof`, {
      method: 'PUT',
      body: JSON.stringify({ postId }),
    }),

  /**
   * DELETE /errand/:id/task/:taskId/proof — remove the task's linked proof (EDITOR+);
   * the task's done state is left as-is.
   * @param id the errand id.
   * @param taskId the task id.
   * @returns the updated errand.
   */
  unlinkTaskProof: (id: string, taskId: string): Promise<Errand> =>
    request<Errand>(`/errand/${id}/task/${taskId}/proof`, { method: 'DELETE' }),

  /**
   * DELETE /errand/:id/task/:taskId — remove a task from a SIMPLE errand (EDITOR+).
   * @param id the errand id.
   * @param taskId the task id.
   * @returns the updated errand (without the task).
   */
  deleteTask: (id: string, taskId: string): Promise<Errand> =>
    request<Errand>(`/errand/${id}/task/${taskId}`, { method: 'DELETE' }),

  /**
   * POST /errand/:id/habit/complete — record a habit completion for today (EDITOR+).
   * Idempotent within a day: repeat calls don't increment the streak.
   * @param id the errand id.
   * @returns the updated errand (with the habit streak).
   */
  completeHabit: (id: string, proofPostId?: string): Promise<Errand> =>
    request<Errand>(
      `/errand/${id}/habit/complete${proofPostId != null ? `?proofPostId=${proofPostId}` : ''}`,
      { method: 'POST' },
    ),
};

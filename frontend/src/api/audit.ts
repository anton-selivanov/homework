// Audit domain: the admin-facing append-only audit trail (who did what, and when).
// Routes through the shared request() helper (api/http).
import type { AuditLogEntry, PagedResponse } from '../types';
import { request } from './http';

/**
 * Log-view filters (all optional; absent/empty means "no filter"). Matches the
 * backend's `GET /audit` query parameters one-to-one.
 */
export interface AuditLogQuery {
  /** Exact action name (from {@link audit.actions}), or '' for any. */
  action?: string;
  /** Case-insensitive username substring, or '' for any. */
  username?: string;
  /** Inclusive local start date (yyyy-MM-dd), or '' for any. */
  from?: string;
  /** Inclusive local end date (yyyy-MM-dd), or '' for any. */
  to?: string;
}

export const audit = {
  /**
   * GET /audit — admin: the audit trail, newest first, paged.
   * @param page the 0-based page.
   * @param size the page size.
   * @param query optional filters (action / username / from / to).
   * @returns one page of log entries.
   */
  getLogs: (
    page: number,
    size: number,
    query: AuditLogQuery = {},
  ): Promise<PagedResponse<AuditLogEntry>> => {
    const params = new URLSearchParams({ page: String(page), size: String(size) });
    if (query.action) params.set('action', query.action);
    if (query.username) params.set('username', query.username);
    if (query.from) params.set('from', query.from);
    if (query.to) params.set('to', query.to);
    return request<PagedResponse<AuditLogEntry>>(`/audit?${params.toString()}`);
  },

  /**
   * GET /audit/actions — admin: the audited-action vocabulary (the filter
   * dropdown's options, served from the backend so the names never drift).
   * @returns the action names.
   */
  actions: (): Promise<string[]> => request<string[]>('/audit/actions'),
};

/**
 * State + orchestration for the admin logs page (`/admin/logs`, admin-only).
 *
 * Owns the filter draft (action / username / date window) and its committed copy —
 * the committed filters are the `usePagedResource` deps, so applying a filter
 * resets the trail and reloads from page 0. `pages/AdminLogs.tsx` stays
 * presentational (JSX only). Reads go through `api/audit.ts` (admin-only on the
 * backend); the action dropdown vocabulary comes from `GET /audit/actions`
 * (single source of truth: `AuditAction`), never hard-coded here.
 */
import { useCallback, useState } from 'react';
import { audit as auditApi } from '../../api/audit';
import type { AuditLogEntry } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { usePagedResource } from '../core/usePagedResource';

/** Filter fields (empty string = no filter). */
export interface LogFilters {
  /** Exact action name (from `audit.actions()`), or '' for any. */
  action: string;
  /** Case-insensitive username substring, or '' for any. */
  username: string;
  /** Inclusive local start date (yyyy-MM-dd), or '' for any. */
  from: string;
  /** Inclusive local end date (yyyy-MM-dd), or '' for any. */
  to: string;
}

/** The empty filter state — every field '' means "no filter". */
export const EMPTY_LOG_FILTERS: LogFilters = { action: '', username: '', from: '', to: '' };

export interface UseAdminAuditLogsReturn {
  /** The log entries loaded so far, newest first. */
  items: AuditLogEntry[];
  loading: boolean;
  loadingMore: boolean;
  error: string;
  hasMore: boolean;
  /** The total number of entries matching the active filters. */
  total: number;
  loadMore: () => void;
  refetch: () => void;
  /** The filter draft shown in the inputs (before it is applied). */
  draft: LogFilters;
  /** Update one draft field. */
  updateDraft: (patch: Partial<LogFilters>) => void;
  /** Commit the draft as the active filters (reloads from page 0) and clear the draft. */
  apply: () => void;
  /** Clear the draft and reload the trail with no filters. */
  reset: () => void;
  /** The audited action names (the filter dropdown's vocabulary). */
  actions: string[];
}

export function useAdminAuditLogs(): UseAdminAuditLogsReturn {
  const [draft, setDraft] = useState<LogFilters>({ ...EMPTY_LOG_FILTERS });
  const [filters, setFilters] = useState<LogFilters>({ ...EMPTY_LOG_FILTERS });

  const { items, loading, loadingMore, error, hasMore, total, loadMore, refetch } =
    usePagedResource((page, size) => auditApi.getLogs(page, size, filters), [filters]);

  const { data: actions } = useFetchResource(() => auditApi.actions(), []);

  const updateDraft = useCallback((patch: Partial<LogFilters>) => {
    setDraft((prev) => ({ ...prev, ...patch }));
  }, []);

  const apply = useCallback(() => {
    setFilters({
      action: draft.action,
      username: draft.username.trim(),
      from: draft.from,
      to: draft.to,
    });
    setDraft({ ...EMPTY_LOG_FILTERS });
  }, [draft]);

  const reset = useCallback(() => {
    setDraft({ ...EMPTY_LOG_FILTERS });
    setFilters({ ...EMPTY_LOG_FILTERS });
  }, []);

  return {
    items,
    loading,
    loadingMore,
    error: error?.message ?? '',
    hasMore,
    total,
    loadMore,
    refetch,
    draft,
    updateDraft,
    apply,
    reset,
    actions: actions ?? [],
  };
}

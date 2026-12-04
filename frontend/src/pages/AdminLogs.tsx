/**
 * AdminLogs page — admin-only view of the append-only audit trail (who did
 * what, and when).
 *
 * `useAdminAuditLogs` owns the filter draft/commit state and the paged trail
 * (`usePagedResource` infinite scroll); this page is presentational only.
 * Filters: action (exact), username (substring), local date window (from/to,
 * inclusive). The trail is read-only — there is no delete/purge flow.
 */
import { useNavigate } from 'react-router-dom';
import styles from './AdminLogs.module.css';
import EmptyState from '../components/ui/EmptyState';
import { useAdminAuditLogs } from '../hooks/admin/useAdminAuditLogs';
import IconButton from '../components/ui/IconButton';
import Button from '../components/ui/Button';
import PageHeader from '../components/ui/PageHeader';
import SelectField from '../components/ui/SelectField';
import TextField from '../components/ui/TextField';
import InfiniteScrollSentinel from '../components/ui/InfiniteScrollSentinel';
import ResourceState from '../components/ui/ResourceState';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { formatLocalDateTime } from '../utils/timezone';

export default function AdminLogsPage() {
  const navigate = useNavigate();
  const logs = useAdminAuditLogs();
  const layout = usePageLayout();

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title="Logs"
        subtitle="Admin only — the append-only audit trail (who did what, and when)"
        layout="center"
        onBack={() => navigate('/admin')}
        backAriaLabel="Back to Admin"
      >
        <IconButton icon={'\u{1F504}'} label="Refresh logs" onClick={logs.refetch} />
      </PageHeader>

      <div className={styles.filters}>
        <SelectField
          id="log-action"
          label="Action"
          value={logs.draft.action}
          onChange={(v) => logs.updateDraft({ action: v })}
          placeholder="All actions"
          options={logs.actions.map((action) => ({ value: action, label: action }))}
        />
        <TextField
          id="log-user"
          label="User"
          value={logs.draft.username}
          onChange={(v) => logs.updateDraft({ username: v })}
          placeholder="Any user"
        />
        <TextField
          id="log-from"
          label="From"
          type="date"
          value={logs.draft.from}
          onChange={(v) => logs.updateDraft({ from: v })}
        />
        <TextField
          id="log-to"
          label="To"
          type="date"
          value={logs.draft.to}
          onChange={(v) => logs.updateDraft({ to: v })}
        />
        <div className={styles.filterActions}>
          <Button
            variant="ghost"
            size="sm"
            onClick={logs.reset}
            title="Reset filters"
            ariaLabel="Reset filters"
          >
            {'\u21BA'}
          </Button>
          {/* 🚀 Apply — the shared icon button, like the 🚀 submit on the errand/quiz surfaces. */}
          <IconButton icon="🚀" label="Apply filters" onClick={logs.apply} />
        </div>
      </div>

      {logs.loading ? (
        <ResourceState loading loadingText="Loading logs…" />
      ) : logs.items.length === 0 ? (
        <EmptyState icon={'\u{1F4DC}'} message="No log entries match." />
      ) : (
        <>
          <p className={styles.totalHint}>
            {logs.items.length} of {logs.total} entries
          </p>
          <ul className={styles.list}>
            {logs.items.map((entry) => (
              <li key={entry.id} className={styles.row}>
                <span className={styles.timestamp}>{formatLocalDateTime(entry.timestamp)}</span>
                <span className={styles.actor}>
                  {entry.username ?? '—'}
                  {entry.role && <span className={styles.roleBadge}>{entry.role}</span>}
                </span>
                <span className={styles.action}>{entry.action}</span>
                <span className={styles.details}>{entry.details || ''}</span>
              </li>
            ))}
          </ul>
          <InfiniteScrollSentinel
            onLoadMore={logs.loadMore}
            disabled={!logs.hasMore || logs.loadingMore}
          >
            {logs.loadingMore && <span className={styles.hint}>Loading more…</span>}
          </InfiniteScrollSentinel>
        </>
      )}
    </div>
  );
}

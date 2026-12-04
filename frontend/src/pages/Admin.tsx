import { Link } from 'react-router-dom';
import styles from './Admin.module.css';
import PageHeader from '../components/ui/PageHeader';
import { usePageLayout } from '../hooks/core/usePageLayout';

/**
 * Admin hub — the landing page behind the 👑 "Admin" nav item (side panel /
 * bottom nav). It groups the admin-only actions — Subjects, Users, Logs and
 * Seeds — as large, tappable rows, so the side panel stays tidy (one "Admin"
 * entry instead of four). The sub-pages (/admin/subjects, /admin/users,
 * /admin/logs, /admin/seeds) are unchanged; this page just links to them.
 * (Password reset lives on the Users → edit page.)
 */
export default function AdminPage() {
  // Shared layout preference — the page width follows the user's chosen column
  // count, so this reads at the same width as the other admin pages.
  const layout = usePageLayout();

  return (
    <div className={styles.container} style={layout.style}>
      {/* The shared page header (the one top bar every page uses): title +
          subtitle — no back button (top-level page). */}
      <PageHeader
        layout="list"
        title={
          <>
            <span aria-hidden="true">{'\u{1F451}'}</span> Admin
          </>
        }
        subtitle="Administration tools (admin only)"
      />

      <div className={`ui-card ${styles.card}`}>
        <div className={styles.actions}>
          <Link to="/admin/subjects" className={styles.actionBtn}>
            <span className={styles.actionIcon} aria-hidden="true">
              {'\u{1F4DA}'}
            </span>
            <span className={styles.actionText}>
              <strong>Subjects</strong>
              <small>Manage subjects &amp; parents</small>
            </span>
          </Link>

          <Link to="/admin/users" className={styles.actionBtn}>
            <span className={styles.actionIcon} aria-hidden="true">
              {'\u{1F465}'}
            </span>
            <span className={styles.actionText}>
              <strong>Users</strong>
              <small>Create &amp; manage accounts</small>
            </span>
          </Link>

          <Link to="/admin/seeds" className={styles.actionBtn}>
            <span className={styles.actionIcon} aria-hidden="true">
              {'\u{1F331}'}
            </span>
            <span className={styles.actionText}>
              <strong>Seeds</strong>
              <small>Apply, drop &amp; import the seed packages</small>
            </span>
          </Link>

          <Link to="/admin/logs" className={styles.actionBtn}>
            <span className={styles.actionIcon} aria-hidden="true">
              {'\u{1F4DC}'}
            </span>
            <span className={styles.actionText}>
              <strong>Logs</strong>
              <small>Review the audit trail</small>
            </span>
          </Link>
        </div>
      </div>
    </div>
  );
}

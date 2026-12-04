/**
 * Admin subjects management page (admin-only route).
 *
 * List + delete subjects here; creation and editing happen on the
 * EditSubject page (`/admin/subjects/new` and `/admin/subjects/:id`).
 * Presentational only — list + delete state live in `useAdminSubjects`
 * (mirrors the `AdminUsers` split).
 */
import { useNavigate } from 'react-router-dom';
import styles from './AdminSubjects.module.css';
import EmptyState from '../components/ui/EmptyState';
import { useAdminSubjects } from '../hooks/admin/useAdminSubjects';
import DeleteConfirm from '../components/ui/DeleteConfirm';
import InlineBanner from '../components/ui/InlineBanner';
import MoreMenu from '../components/ui/MoreMenu';
import PageHeader from '../components/ui/PageHeader';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import CreateButton from '../components/ui/CreateButton';
import ResourceState from '../components/ui/ResourceState';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useSeederToggle } from '../hooks/seeders/useSeederToggle';

export default function AdminSubjectsPage() {
  const navigate = useNavigate();
  const page = useAdminSubjects();
  // Shared layout preference — the list width follows the user's chosen column
  // count, so this reads at the same width as the other list pages.
  const layout = usePageLayout();
  // Admin 🌱 seeder toggle (ADMIN + active seeder only): add / remove this subject to /
  // from the active seeder (captured by its name).
  const seeder = useSeederToggle('subject');

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title="Subjects"
        subtitle="Admin only — manage subjects; parent subjects are hidden from kids"
        onBack={() => navigate('/admin')}
        backAriaLabel="Back to Admin"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
      >
        <CreateButton
          icon={'\u{1F4DA}'}
          label="New subject"
          onClick={() => navigate('/admin/subjects/new')}
        />
      </PageHeader>

      {page.loading ? (
        <ResourceState loading loadingText="Loading subjects…" />
      ) : (
        <>
          {page.subjects.length === 0 && (
            <EmptyState icon={'\u{1F4DA}'} message="No subjects yet." />
          )}
          <ul className={styles.list}>
            {page.subjects.map((subject) => (
              <li key={subject.id} className={styles.row}>
                <div className={styles.rowMain}>
                  <span
                    className={styles.colorDot}
                    style={{ background: subject.color ?? 'transparent' }}
                    aria-hidden="true"
                  />
                  <div className={styles.rowText}>
                    <span className={styles.rowName}>
                      {subject.name}
                      {subject.parent && <span className={styles.parentBadge}>parent</span>}
                    </span>
                    {subject.description && (
                      <span className={styles.rowDesc}>{subject.description}</span>
                    )}
                  </div>
                </div>
                <div className={styles.actions}>
                  {/* Edit/Delete live behind a quiet "⋯" menu (same as the post / quiz cards). */}
                  <MoreMenu
                    label={`Subject: ${subject.name}`}
                    items={[
                      {
                        icon: '✏️',
                        label: 'Edit',
                        onClick: () => navigate(`/admin/subjects/${subject.id}`),
                      },
                      ...(seeder.canToggle
                        ? [
                            {
                              icon: '🌱',
                              label: seeder.isMember(subject.name)
                                ? 'Remove from seeder'
                                : `Add to '${seeder.seederName}'`,
                              onClick: () => void seeder.toggle(String(subject.id), subject.name),
                            },
                          ]
                        : []),
                      {
                        icon: '🗑️',
                        label: 'Delete',
                        onClick: () => page.requestDelete(subject),
                        destructive: true,
                      },
                    ]}
                  />
                </div>
              </li>
            ))}
          </ul>
        </>
      )}

      {page.deleteMessage && <InlineBanner tone="success" message={page.deleteMessage} />}

      {page.deleteTarget && (
        <DeleteConfirm
          entity="Subject"
          message={`Delete "${page.deleteTarget.name}"? Posts, occasions and errands under it keep their data but lose the link.`}
          onConfirm={page.handleConfirmDelete}
          onCancel={page.cancelDelete}
        />
      )}
    </div>
  );
}

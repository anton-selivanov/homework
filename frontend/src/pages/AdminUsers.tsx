/**
 * AdminUsers page — admin-only management of every account (all roles).
 *
 * Lists the users with their role + parent/active state; editing and creation
 * live on the EditUser page (mirrors the `AdminSubjects` → `EditSubject` split:
 * list here, form there). `useAdminUsers` owns the fetch; this page is
 * presentational only.
 */
import { useNavigate } from 'react-router-dom';
import styles from './AdminUsers.module.css';
import EmptyState from '../components/ui/EmptyState';
import { useAdminUsers } from '../hooks/admin/useAdminUsers';
import PageHeader from '../components/ui/PageHeader';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import MoreMenu from '../components/ui/MoreMenu';
import ResourceState from '../components/ui/ResourceState';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useSeederToggle } from '../hooks/seeders/useSeederToggle';
import CreateButton from '../components/ui/CreateButton';

export default function AdminUsersPage() {
  const navigate = useNavigate();
  const page = useAdminUsers();
  const layout = usePageLayout();
  // Admin 🌱 seeder toggle (ADMIN + active seeder only): add / remove this account to /
  // from the active seeder (captured by its login, with its current password hash).
  const seeder = useSeederToggle('user');

  const roleClass = (role: string) =>
    role === 'ADMIN' ? styles.admin : role === 'EDITOR' ? styles.editor : styles.reader;

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title="Users"
        subtitle="Admin only — manage accounts, roles & access"
        onBack={() => navigate('/admin')}
        backAriaLabel="Back to Admin"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
      >
        <CreateButton
          icon={'\u{1F464}'}
          label="New user"
          onClick={() => navigate('/admin/users/new')}
        />
      </PageHeader>

      {page.loading ? (
        <ResourceState loading loadingText="Loading users…" />
      ) : (
        <>
          {page.users.length === 0 && <EmptyState icon={'\u{1F465}'} message="No users yet." />}
          <ul className={styles.list}>
            {page.users.map((user) => (
              <li key={user.id} className={styles.row}>
                <div className={styles.rowMain}>
                  <div className={styles.rowText}>
                    <span className={styles.rowName}>
                      {user.username}
                      {user.nickname ? ` (${user.nickname})` : ''}
                      <span className={`${styles.badge} ${roleClass(user.role)}`}>{user.role}</span>
                      {user.parent && (
                        <span className={`${styles.badge} ${styles.parentBadge}`}>parent</span>
                      )}
                      {!user.active && (
                        <span className={`${styles.badge} ${styles.inactiveBadge}`}>inactive</span>
                      )}
                    </span>
                    <span className={styles.rowDesc}>{user.email}</span>
                  </div>
                </div>
                <div className={styles.actions}>
                  <MoreMenu
                    label={`User: ${user.username}`}
                    items={[
                      {
                        icon: '✏️',
                        label: 'Edit',
                        onClick: () => navigate(`/admin/users/${user.id}`),
                      },
                      ...(seeder.canToggle
                        ? [
                            {
                              icon: '🌱',
                              label: seeder.isMember(user.username)
                                ? 'Remove from seeder'
                                : `Add to '${seeder.seederName}'`,
                              onClick: () => void seeder.toggle(String(user.id), user.username),
                            },
                          ]
                        : []),
                    ]}
                  />
                </div>
              </li>
            ))}
          </ul>
        </>
      )}
    </div>
  );
}

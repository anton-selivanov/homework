/**
 * EditUser page — admin-only create/edit for a single account.
 *
 * Handles both `/admin/users/new` (create) and `/admin/users/:id` (edit) via
 * `params.id` (mirrors `EditSubject`): `isCreate` is true when there's no id.
 *
 * `useEditUser` owns the form state, validation, and the API call; this page is
 * presentational only.
 *
 * Fields: username (immutable on edit), email, role, parent, active, and an
 * optional password reset (required on create).
 */
import { useNavigate, useParams } from 'react-router-dom';
import styles from './EditUser.module.css';
import { useEditUser } from '../hooks/admin/useEditUser';
import { useSeederToggle } from '../hooks/seeders/useSeederToggle';
import type { Role } from '../types';
import InlineBanner from '../components/ui/InlineBanner';
import ResourceState from '../components/ui/ResourceState';
import EmptyState from '../components/ui/EmptyState';
import PageHeader from '../components/ui/PageHeader';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import CheckboxField from '../components/ui/CheckboxField';
import TextField from '../components/ui/TextField';
import SelectField from '../components/ui/SelectField';
import IconButton from '../components/ui/IconButton';
import SeederToggleButton from '../components/ui/SeederToggleButton';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useBack } from '../hooks/core/useBack';
import { fieldGridColumns } from '../utils/layout';

const LIST_PATH = '/admin/users';

const ROLES: { value: Role; label: string }[] = [
  { value: 'READER', label: 'READER (read-only)' },
  { value: 'EDITOR', label: 'EDITOR (create/edit content)' },
  { value: 'ADMIN', label: 'ADMIN (full access)' },
];

export default function EditUserPage() {
  const navigate = useNavigate();
  const { id: userId } = useParams<{ id: string }>();
  const form = useEditUser(() => navigate(LIST_PATH));
  const layout = usePageLayout();
  const seeder = useSeederToggle('user');

  const goBack = useBack(LIST_PATH);

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title={form.isCreate ? 'New user' : 'Edit user'}
        onBack={goBack}
        backAriaLabel="Back (discards unsaved changes)"
        leadingSlot={<LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />}
      >
        <IconButton
          icon="💾"
          label={form.isCreate ? 'Create user' : 'Save changes'}
          onClick={() => form.handleSave()}
          disabled={!form.canSave}
        />
        {/* 🌱 only in edit mode — a new (unsaved) user has no id to capture yet. */}
        {seeder.canToggle && !form.isCreate && (
          <SeederToggleButton
            isMember={seeder.isMember(form.username)}
            onToggle={() => {
              if (userId) void seeder.toggle(userId, form.username);
            }}
            seederName={seeder.seederName}
            disabled={seeder.busy}
          />
        )}
      </PageHeader>

      {form.loading ? (
        <ResourceState loading loadingText="Loading user…" />
      ) : form.notFound || form.loadError ? (
        <EmptyState variant="notFound" message={form.loadError ?? 'User not found.'} />
      ) : (
        <form className={styles.form} onSubmit={form.handleSave} noValidate>
          {/* The four fields share one responsive grid (driven by the layout
              preference via `fieldGridColumns`): 1 column → stacked; 2+ columns →
              two per row (Username|Nickname, then Email|Role). */}
          <div
            className={styles.fieldGrid}
            style={{ gridTemplateColumns: fieldGridColumns(layout.columns, 2) }}
          >
            <TextField
              id="user-username"
              label="Username"
              labelAside={!form.isCreate ? '(cannot change)' : undefined}
              value={form.username}
              onChange={form.setUsername}
              placeholder="e.g. reader"
              disabled={!form.isCreate}
              autoFocus={form.isCreate}
            />

            <TextField
              id="user-nickname"
              label="Nickname"
              labelAside="(optional — a pseudonym readers see in place of the username, so the real editor name stays hidden)"
              value={form.nickname}
              onChange={form.setNickname}
              placeholder="e.g. Car"
              maxLength={32}
            />

            <TextField
              id="user-email"
              label="Email"
              type="email"
              value={form.email}
              onChange={form.setEmail}
              placeholder="e.g. reader@family.com"
            />

            <SelectField
              id="user-role"
              label="Role"
              value={form.role}
              onChange={(v) => form.setRole(v as Role)}
              options={ROLES}
            />
          </div>

          <div className={styles.toggles}>
            <CheckboxField
              label="Parent account (sees parent subjects)"
              checked={form.parent}
              onChange={form.setParent}
            />
            <CheckboxField
              label="Active (can log in)"
              checked={form.active}
              onChange={form.setActive}
            />
          </div>

          <div
            className={styles.pwRow}
            style={{ gridTemplateColumns: fieldGridColumns(layout.columns, 2) }}
          >
            <TextField
              id="user-password"
              label={form.isCreate ? 'Password' : 'Reset password (optional)'}
              type="password"
              value={form.password}
              onChange={form.setPassword}
              placeholder={form.isCreate ? 'Set a password (min 3)' : 'Leave blank to keep current'}
              required={form.isCreate}
            />
            <TextField
              id="user-confirm-password"
              label="Confirm password"
              type="password"
              value={form.confirmPassword}
              onChange={form.setConfirmPassword}
              placeholder="Confirm password"
            />
          </div>

          {form.saveError && (
            <InlineBanner tone="error" message={form.saveError} onDismiss={form.clearErrors} />
          )}
        </form>
      )}
    </div>
  );
}

/**
 * Personal settings page (gear icon in the sidebar / bottom nav).
 *
 * Lets every authenticated user store their defaults: the subject filter
 * applied when opening the posts page, and the shared layout-column count
 * (1–4). Presentational only — state + the autosave flow live in
 * `useSettingsPage`.
 *
 * There is no Save button: discrete choices (select / radio / checkbox) save
 * on change, free text (nickname, items per page) on blur. The header flashes
 * "Saving…" while the PUT is in flight and "✓ Saved" right after; if the
 * server rejects a change the error banner explains why.
 */
import styles from './Settings.module.css';
import { useUser } from '../context/UserContext';
import { useSettingsPage } from '../hooks/pages/useSettingsPage';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { canEdit } from '../domain/permissions';
import InlineBanner from '../components/ui/InlineBanner';
import LayoutColumnsSelect from '../components/ui/LayoutColumnsSelect';
import PageHeader from '../components/ui/PageHeader';
import CheckboxField from '../components/ui/CheckboxField';
import TextField from '../components/ui/TextField';
import SelectField from '../components/ui/SelectField';

export default function SettingsPage() {
  const { user, role } = useUser();
  const page = useSettingsPage();
  // Shared layout preference — the page width follows the user's chosen column
  // count, so it reads at the same width as every other page. The 1–4 select
  // sits in the header row, wired to the same shared setter as every other page.
  const layout = usePageLayout();
  // Staff-only (editors) features — errand auto-reports, name display and
  // favourites: readers never see these toggles.
  const isStaff = canEdit(role);

  return (
    <div className={styles.container} style={layout.style}>
      {/* Page header — the shared PageHeader ('list' layout): the title +
          subtitle on the left, the autosave status + shared 1–4 layout selector
          on the right. */}
      <PageHeader
        title="Settings"
        layout="list"
        subtitle="Personal defaults for this account — saved automatically"
      >
        {(page.saving || page.saved) && (
          <span className={page.saving ? styles.saving : styles.saved} role="status">
            {page.saving ? 'Saving…' : '✓ Saved'}
          </span>
        )}
        <LayoutColumnsSelect value={layout.columns} onChange={layout.setColumns} />
      </PageHeader>

      {page.error && (
        <InlineBanner tone="error" message={page.error} onDismiss={page.clearErrors} />
      )}

      <div className={`ui-card ${styles.card}`}>
        <form className={styles.form}>
          {/* Nickname + default subject share one row only in multi-column layout
              (two columns, each field keeping its stacked label → input → hint
              layout); in single-column layout each takes its own full-width row.
              "Items per page" is editors-only (readers are always the app default
              of 10, enforced in `SettingsProvider`) and wraps to the next row. */}
          <div className={layout.columns > 1 ? styles.fieldRow : undefined}>
            <TextField
              id="nickname"
              label="Your nickname"
              value={page.form.nickname ?? ''}
              onChange={page.setNickname}
              onBlur={() => page.saveNickname()}
              placeholder="e.g. Car"
              maxLength={32}
              hint="The name readers see in place of your username. It's a pseudonym — it shadows your real editor name so it isn't mistaken for, or used as, your true identity. Leave it blank to fall back to your username."
            />

            <SelectField
              id="defaultSubject"
              label="Default subject filter"
              value={page.form.defaultSubjectId ?? ''}
              onChange={(v) => page.setDefaultSubjectId(v || null)}
              placeholder="All subjects"
              options={page.subjects.map((s) => ({ value: s.id, label: s.name }))}
            />

            {canEdit(role) && (
              <TextField
                id="pageSize"
                label="Items per page (infinite scroll)"
                type="number"
                min={1}
                max={100}
                step={1}
                inputMode="numeric"
                value={page.form.pageSize ?? ''}
                onChange={page.setPageSize}
                onBlur={() => page.savePageSize()}
                placeholder="10"
                hint="How many items each list (Posts, Favourites, Search…) loads before you scroll for more — a whole number from 1 to 100. Leave blank for the default (10)."
              />
            )}
          </div>

          {/* Errand auto-reports are a staff-only concern: readers cannot read errands
              at all (and therefore own/assign none), so the toggle is hidden from them. */}
          {isStaff && (
            <div>
              <CheckboxField
                id="showErrandReports"
                label="Show errand auto-reports in the posts feed"
                hint="(auto-generated reports for errands you own or are assigned to)"
                checked={Boolean(page.form.showErrandReports)}
                onChange={page.setShowErrandReports}
              />
            </div>
          )}

          {isStaff && (
            <div>
              <CheckboxField
                id="nameDisplay"
                label="Use usernames instead of nicknames"
                hint="(the default; how you see others' names in the author/assignee pickers — readers always see nicknames)"
                checked={page.form.nameDisplay !== 'NICKNAMES'}
                onChange={(v) => page.setNameDisplay(v ? 'DEFAULT' : 'NICKNAMES')}
              />
            </div>
          )}

          {isStaff && (
            <div>
              <CheckboxField
                id="favouritePosts"
                label="Enable favourites"
                hint="(star posts, occasions and errands; they collect on your Favourites page)"
                checked={Boolean(page.form.favouritePostsEnabled)}
                onChange={page.setFavouritePostsEnabled}
              />
            </div>
          )}
        </form>

        <div className={styles.info}>
          <p>
            Current user: <strong>{user?.username}</strong> ({user?.role}) ·{' '}
            {page.isParent ? 'parent account' : 'standard account'}
          </p>
        </div>
      </div>
    </div>
  );
}

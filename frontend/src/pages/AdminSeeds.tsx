/**
 * AdminSeeds page — the admin-only seed management surface (route /admin/seeds),
 * reached from the 👑 Admin hub. It hosts the seeders card (moved here from the
 * Settings page, where it was a poor fit — seeds are an admin concern, not a
 * personal setting):
 *
 * - **Seeders** — the individual seed packages (self-contained JSON bundles on
 *   the server): run / drop / export each one, or import a new one.
 *
 * State + the API calls live in `useSeedPackages`; the page stays presentational.
 * The route is ADMIN-only (wrapped in `RequireRole`), so the hook's calls can
 * never hit the API as a non-admin; a drop is destructive, so it confirms first.
 */
import { useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import styles from './AdminSeeds.module.css';
import ConfirmDialog from '../components/ui/ConfirmDialog';
import CreateButton from '../components/ui/CreateButton';
import IconButton from '../components/ui/IconButton';
import InlineBanner from '../components/ui/InlineBanner';
import MoreMenu from '../components/ui/MoreMenu';
import PageHeader from '../components/ui/PageHeader';
import { usePageLayout } from '../hooks/core/usePageLayout';
import { useSeedPackages } from '../hooks/seeders/useSeedPackages';

export default function AdminSeedsPage() {
  const navigate = useNavigate();
  // Shared layout preference — the page width follows the user's chosen column
  // count, so it reads at the same width as the other admin pages.
  const layout = usePageLayout();
  // The ADMIN-only per-seeder card (run / drop / export / import the individual seeders).
  const seedPackages = useSeedPackages();
  // The hidden file input the 📂 import button opens (a <button> can't be a
  // <label>, so the click is forwarded to the input via this ref).
  const importInputRef = useRef<HTMLInputElement>(null);

  return (
    <div className={styles.container} style={layout.style}>
      <PageHeader
        title="Seeders"
        subtitle="Admin only — create, edit, apply, drop, export & import the seed packages"
        layout="center"
        onBack={() => navigate('/admin')}
        backAriaLabel="Back to Admin"
      >
        {/* The two creation paths (a fresh empty seeder, or import an existing one)
            live in the single title row. A <button> can't be a <label>, so the 📂
            click is forwarded to the hidden file input via ref (it resets so the
            same file can be re-imported). */}
        <input
          ref={importInputRef}
          id="seeder-import"
          type="file"
          accept="application/json,.json,application/zip,.zip"
          className={styles.importInput}
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) seedPackages.importSeeder(file);
            e.target.value = '';
          }}
        />
        <CreateButton
          icon={'\u{1F331}'}
          label="New seeder"
          onClick={() => {
            if (seedPackages.busy === null) seedPackages.createSeeder();
          }}
        />
        <IconButton
          icon="📂"
          label={seedPackages.busy === 'import' ? 'Importing…' : 'Import a seeder (JSON or zip)'}
          onClick={() => importInputRef.current?.click()}
          disabled={seedPackages.busy !== null}
        />
      </PageHeader>

      {/* The per-seeder (seed package) card — run / drop / export / import the
          individual seeders (self-contained JSON bundles on the server). State +
          the API calls live in `useSeedPackages`; a drop is destructive, so it
          confirms first. */}
      <div className={`ui-card ${styles.card}`}>
        <p className={styles.seedHint}>
          The individual seed packages — self-contained JSON bundles on the server. Create one (or
          import / copy / rename it), then mark it <strong>editing 🌱</strong> and add posts /
          occasions / errands / quizzes / subjects / users to it from their detail pages (the 🌱
          button). Run one to apply it (idempotent), drop it to remove exactly what it seeded, or
          move it to and from disc.
        </p>

        {seedPackages.loading ? (
          <p className={styles.seedHint}>Loading seeders…</p>
        ) : seedPackages.seeders.length === 0 ? (
          <p className={styles.seedHint}>No seeders on the server yet — import one below.</p>
        ) : (
          <ul className={styles.seederList}>
            {seedPackages.seeders.map((seeder) => (
              <li key={seeder.id} className={styles.seederRow}>
                <div className={styles.seederMeta}>
                  <div className={styles.seederNameLine}>
                    <strong>{seeder.name}</strong>
                    {/* Which folder it lives in — public (committed to git) or private (local). */}
                    <span
                      className={
                        seeder.scope === 'public' ? styles.scopePublicChip : styles.scopePrivateChip
                      }
                      role="status"
                    >
                      {seeder.scope === 'public' ? '🌐 public' : '🔒 private'}
                    </span>
                    {/* How many entities the seeder carries (0 for a fresh empty one). */}
                    <span className={styles.countChip} role="status">
                      {seeder.entityCount} {seeder.entityCount === 1 ? 'entry' : 'entries'}
                    </span>
                    {/* The single seeder currently being edited (the 🌱 toggle target). */}
                    {seeder.active && (
                      <span className={styles.activeChip} role="status">
                        🌱 editing
                      </span>
                    )}
                    {/* The seeded state, live from the server: the content rows a drop
                        would remove (its specs.seed-flagged rows) and/or the accounts it
                        owns (never dropped). The 🧹 below is gated on the content rows. */}
                    {seeder.seededRows > 0 || seeder.seededUsers > 0 ? (
                      <span className={styles.seededChip} role="status">
                        ✓{' '}
                        {seeder.seededRows > 0
                          ? `${seeder.seededRows} row${seeder.seededRows === 1 ? '' : 's'}`
                          : ''}
                        {seeder.seededRows > 0 && seeder.seededUsers > 0 ? ' · ' : ''}
                        {seeder.seededUsers > 0
                          ? `${seeder.seededUsers} user${seeder.seededUsers === 1 ? '' : 's'}`
                          : ''}
                      </span>
                    ) : (
                      <span className={styles.notSeededChip}>not seeded</span>
                    )}
                  </div>
                  <span>{seeder.description}</span>
                </div>
                {/* Run / Drop / Export live behind a quiet "⋯" menu (like the other
                    lists). Drop is offered only when the seeder has content rows to
                    drop (accounts are never dropped); items are inert while an action
                    is in flight. */}
                <div className={styles.seederRowActions}>
                  <MoreMenu
                    label={`Seeder: ${seeder.name}`}
                    items={[
                      {
                        icon: seeder.active ? '🛑' : '🌱',
                        label: seeder.active ? 'Stop' : 'Edit',
                        onClick: () => {
                          if (seedPackages.busy === null)
                            seedPackages.setActiveSeeder(seeder.active ? null : seeder.id);
                        },
                      },
                      {
                        icon: '🚀',
                        label: 'Run',
                        onClick: () => {
                          if (seedPackages.busy !== seeder.id) seedPackages.runSeeder(seeder.id);
                        },
                      },
                      ...(seeder.seededRows > 0
                        ? [
                            {
                              icon: '🧹',
                              label: 'Drop',
                              onClick: () => {
                                if (seedPackages.busy === null) seedPackages.requestDrop(seeder.id);
                              },
                              destructive: true,
                            },
                          ]
                        : []),
                      {
                        icon: '💾',
                        label: 'Export',
                        onClick: () => {
                          if (seedPackages.busy === null) seedPackages.exportSeeder(seeder.id);
                        },
                      },
                      {
                        icon: '📄',
                        label: 'Copy',
                        onClick: () => {
                          if (seedPackages.busy === null) seedPackages.copySeeder(seeder.id);
                        },
                      },
                      {
                        icon: '✏️',
                        label: 'Rename',
                        onClick: () => {
                          if (seedPackages.busy === null) seedPackages.renameSeeder(seeder.id);
                        },
                      },
                      {
                        icon: seeder.scope === 'public' ? '📥' : '📤',
                        label: seeder.scope === 'public' ? 'Private' : 'Public',
                        onClick: () => {
                          if (seedPackages.busy === null) seedPackages.moveSeeder(seeder.id);
                        },
                      },
                    ]}
                  />
                </div>
              </li>
            ))}
          </ul>
        )}

        {seedPackages.error && (
          <InlineBanner
            tone="error"
            message={seedPackages.error}
            onDismiss={seedPackages.clearError}
            className={styles.seedBanner}
          />
        )}
        {seedPackages.done && (
          <p className={styles.seedDone} role="status">
            {seedPackages.done}
          </p>
        )}
        {seedPackages.confirmDropOpen && (
          <ConfirmDialog
            title="Drop this seeder's content?"
            message={`This removes exactly the rows the '${seedPackages.dropTargetId}' seeder created (matched by its flag). Accounts and everything else you created stay untouched.`}
            confirmLabel="Drop it"
            variant="destructive"
            onConfirm={seedPackages.confirmDrop}
            onCancel={seedPackages.cancelDrop}
          />
        )}
      </div>
    </div>
  );
}

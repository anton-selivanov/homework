/**
 * The ADMIN-only per-seeder actions on the settings page: run / drop / export / import
 * the individual seeders (seed packages).
 *
 * A seeder is a self-contained bundle on the server; running one applies its content
 * (idempotent), dropping one removes exactly what it seeded (matched by its flag), and
 * export/import move the package to and from disc — a media package as a `.zip` (its
 * package.json + media files), a plain one as a `.json`. A drop is destructive, so it goes
 * through the shared `ConfirmDialog` before the call is made. State + the API calls live
 * here; the page stays presentational, mirroring the `useSettingsPage` split.
 */
import { useCallback, useEffect, useState } from 'react';
import { seed as seedApi } from '../../api/seed';
import type { SeedPackageSummary } from '../../types';
import { getErrorMessage } from '../../utils/errors';

export interface UseSeedPackagesReturn {
  seeders: SeedPackageSummary[];
  loading: boolean;
  reload: () => void;
  /** The seeder id in flight (its buttons show a loading label), or `'import'`, or `null`. */
  busy: string | null;
  /** Server-side failure (user-friendly), or `''` when none. */
  error: string;
  clearError: () => void;
  /** One-line confirmation after a successful action, or `''` when none. */
  done: string;
  runSeeder: (id: string) => void;
  confirmDropOpen: boolean;
  dropTargetId: string | null;
  requestDrop: (id: string) => void;
  cancelDrop: () => void;
  confirmDrop: () => void;
  /** Download one seeder to disc (export) — a `.zip` for a media package, a `.json` otherwise. */
  exportSeeder: (id: string) => void;
  /** Import (create / replace) a seeder from a chosen `.zip` or `.json` file. */
  importSeeder: (file: File) => void;
  /** Create a fresh empty seeder (the "New seeder" button). */
  createSeeder: () => void;
  /** Copy a seeder (a new `<id>-copy`). */
  copySeeder: (id: string) => void;
  /** Rename a seeder's visible name (via `window.prompt`). */
  renameSeeder: (id: string) => void;
  /** Move a seeder to the opposite scope (public ↔ private). */
  moveSeeder: (id: string) => void;
  /** Make a seeder the active editable target (or clear it with `null`). */
  setActiveSeeder: (id: string | null) => void;
}

/** Trigger a browser download of a blob as `name`. */
function downloadBlob(filename: string, blob: Blob): void {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  document.body.appendChild(anchor);
  anchor.click();
  anchor.remove();
  URL.revokeObjectURL(url);
}

export function useSeedPackages(): UseSeedPackagesReturn {
  const [seeders, setSeeders] = useState<SeedPackageSummary[]>([]);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState<string | null>(null);
  const [error, setError] = useState('');
  const [done, setDone] = useState('');
  const [dropTargetId, setDropTargetId] = useState<string | null>(null);

  const reload = useCallback(() => {
    setLoading(true);
    seedApi
      .listPackages()
      .then(setSeeders)
      .catch((e) => setError(getErrorMessage(e, 'Failed to load the seeders')))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    reload();
  }, [reload]);

  const runSeeder = useCallback(
    (id: string) => {
      setBusy(id);
      setError('');
      setDone('');
      seedApi
        .runPackage(id)
        .then((result) => {
          setDone(`Seeded '${id}' — ${result.rows} row(s) flagged.`);
          reload();
        })
        .catch((e) => setError(getErrorMessage(e, `Failed to seed '${id}'`)))
        .finally(() => setBusy(null));
    },
    [reload],
  );

  const requestDrop = useCallback((id: string) => setDropTargetId(id), []);
  const cancelDrop = useCallback(() => setDropTargetId(null), []);

  const confirmDrop = useCallback(() => {
    const id = dropTargetId;
    setDropTargetId(null);
    if (!id) return;
    setBusy(id);
    setError('');
    setDone('');
    seedApi
      .dropPackage(id)
      .then((result) => {
        setDone(
          result.rows > 0
            ? `Dropped '${id}' — ${result.rows} row(s) removed.`
            : `Nothing to drop for '${id}'.`,
        );
        reload();
      })
      .catch((e) => setError(getErrorMessage(e, `Failed to drop '${id}'`)))
      .finally(() => setBusy(null));
  }, [dropTargetId, reload]);

  const exportSeeder = useCallback((id: string) => {
    setError('');
    setDone('');
    seedApi
      .exportPackage(id)
      .then(({ blob, filename }) => {
        downloadBlob(filename, blob);
        setDone(`Exported '${id}' (${filename}).`);
      })
      .catch((e) => setError(getErrorMessage(e, `Failed to export '${id}'`)));
  }, []);

  const importSeeder = useCallback(
    (file: File) => {
      setBusy('import');
      setError('');
      setDone('');
      seedApi
        .importPackage(file)
        .then((seedPackage) => {
          setDone(`Imported seeder '${(seedPackage as { id?: string }).id ?? file.name}'.`);
          reload();
        })
        .catch((e) => setError(getErrorMessage(e, 'Failed to import the seeder')))
        .finally(() => setBusy(null));
    },
    [reload],
  );

  const createSeeder = useCallback(() => {
    setBusy('new');
    setError('');
    setDone('');
    seedApi
      .createPackage()
      .then((created) => {
        setDone(`Created seeder '${(created as { id?: string }).id}'.`);
        reload();
      })
      .catch((e) => setError(getErrorMessage(e, 'Failed to create a seeder')))
      .finally(() => setBusy(null));
  }, [reload]);

  const copySeeder = useCallback(
    (id: string) => {
      setBusy(id);
      setError('');
      setDone('');
      seedApi
        .copyPackage(id)
        .then((copy) => {
          setDone(`Copied '${id}' to '${(copy as { id?: string }).id}'.`);
          reload();
        })
        .catch((e) => setError(getErrorMessage(e, `Failed to copy '${id}'`)))
        .finally(() => setBusy(null));
    },
    [reload],
  );

  const renameSeeder = useCallback(
    (id: string) => {
      const current = seeders.find((s) => s.id === id)?.name ?? id;
      const name = window.prompt('Rename this seeder', current);
      if (name == null || name.trim() === '' || name.trim() === current) return;
      setBusy(id);
      setError('');
      setDone('');
      seedApi
        .renamePackage(id, name.trim())
        .then(() => {
          setDone(`Renamed '${id}' to '${name.trim()}'.`);
          reload();
        })
        .catch((e) => setError(getErrorMessage(e, `Failed to rename '${id}'`)))
        .finally(() => setBusy(null));
    },
    [seeders, reload],
  );

  const moveSeeder = useCallback(
    (id: string) => {
      const current = seeders.find((s) => s.id === id)?.scope ?? 'private';
      const target = current === 'public' ? 'private' : 'public';
      setBusy(id);
      setError('');
      setDone('');
      seedApi
        .movePackage(id, target)
        .then(() => {
          setDone(`Moved '${id}' to the ${target} folder.`);
          reload();
        })
        .catch((e) => setError(getErrorMessage(e, `Failed to move '${id}'`)))
        .finally(() => setBusy(null));
    },
    [seeders, reload],
  );

  const setActiveSeeder = useCallback(
    (id: string | null) => {
      setError('');
      setDone('');
      seedApi
        .setActive(id)
        .then((active) => {
          if (active.id)
            setDone(
              `Editing '${active.name ?? active.id}' now — use the 🌱 button on a detail page.`,
            );
          else setDone('No seeder is being edited now.');
          reload();
        })
        .catch((e) => setError(getErrorMessage(e, 'Failed to change the active seeder')));
    },
    [reload],
  );

  const clearError = useCallback(() => setError(''), []);

  return {
    seeders,
    loading,
    reload,
    busy,
    error,
    clearError,
    done,
    runSeeder,
    confirmDropOpen: dropTargetId !== null,
    dropTargetId,
    requestDrop,
    cancelDrop,
    confirmDrop,
    exportSeeder,
    importSeeder,
    createSeeder,
    copySeeder,
    renameSeeder,
    moveSeeder,
    setActiveSeeder,
  };
}

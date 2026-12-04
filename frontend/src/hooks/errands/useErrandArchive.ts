/**
 * Archive / unarchive for errands (owner or ADMIN only) — the single owner of
 * this operation, shared by the list and detail controllers.
 *
 * Owns the permission check (`canArchiveErrand`), the per-id in-flight guard
 * (a double-click can't fire two requests), and the error surface
 * (`useActionError`). It is expressed in the general, per-errand form
 * (`archive(errand)` / `unarchive(errand)` + `archivingId`), which is exactly
 * what the list's per-card buttons need; `useErrandDetail` adapts it to the
 * single-errand top-bar toggle. Keeping both paths on one implementation means
 * the two surfaces (and their error messages) can't drift.
 */
import { useState, useCallback } from 'react';
import { errands } from '../../api/errands';
import type { Errand } from '../../types';
import { useUser } from '../../context/UserContext';
import { canArchiveErrand } from '../../domain/permissions';
import { useActionError } from '../core/useActionError';

export interface UseErrandArchiveOptions {
  /** Reload the list / errand after a successful toggle. */
  refetch: () => void;
  /** Optional: called after a successful toggle (the detail page leaves for the list). */
  onDone?: () => void;
}

export interface UseErrandArchiveReturn {
  /** Whether the current user may archive/unarchive the given errand. */
  canArchive: (errand: Errand) => boolean;
  /** In-flight archive/unarchive errand id (guards double-clicks), or `null`. */
  archivingId: string | null;
  /** A failed archive/unarchive (surfaced as an error banner), or `''` when none. */
  archiveError: string;
  /** Dismiss the archive/unarchive error. */
  dismissArchiveError: () => void;
  /** Archive (hide) the errand — owner/ADMIN only; the server enforces it. */
  archive: (errand: Errand) => Promise<void>;
  /** Unarchive (restore) the errand. */
  unarchive: (errand: Errand) => Promise<void>;
}

export function useErrandArchive({
  refetch,
  onDone,
}: UseErrandArchiveOptions): UseErrandArchiveReturn {
  const { user } = useUser();
  const {
    error: archiveError,
    clear: dismissArchiveError,
    run,
  } = useActionError('Could not update the archive state');
  const [archivingId, setArchivingId] = useState<string | null>(null);

  const canArchive = useCallback((errand: Errand) => canArchiveErrand(errand, user), [user]);

  const runArchive = useCallback(
    async (errand: Errand, action: 'archive' | 'unarchive') => {
      if (archivingId != null) return;
      setArchivingId(errand.id);
      const ok = await run(async () => {
        if (action === 'archive') {
          await errands.archiveErrand(errand.id);
        } else {
          await errands.unarchiveErrand(errand.id);
        }
        refetch();
      });
      setArchivingId(null);
      if (ok) onDone?.();
    },
    [archivingId, run, refetch, onDone],
  );

  const archive = useCallback((errand: Errand) => runArchive(errand, 'archive'), [runArchive]);
  const unarchive = useCallback((errand: Errand) => runArchive(errand, 'unarchive'), [runArchive]);

  return {
    canArchive,
    archivingId,
    archiveError,
    dismissArchiveError,
    archive,
    unarchive,
  };
}

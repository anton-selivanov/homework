/**
 * Personal favourites (editors only) — a small, reusable hook that reads the
 * viewer's starred ids from the shared `SettingsContext` and toggles membership
 * by saving the full settings blob.
 *
 * The starred set is ONE consolidated list (`favouriteIds`): ids are unique
 * across posts, occasions and errands, so a single list is the source of truth
 * for all three kinds (the backend's `GET /favourites` resolves each id against
 * all three domains).
 *
 * The feature is gated two ways (both must be true for `canFavourite`):
 *   - the viewer is an EDITOR / ADMIN (`canEdit`), and
 *   - they have turned "Enable favourites" on in their own settings
 *     (`favouritePostsEnabled` — the single on/off switch that gates every kind).
 *
 * `toggleFavourite(id)` adds the id to — or removes it from — `favouriteIds`,
 * then persists the whole blob via `saveSettings` (a full replacement, so the
 * rest of the settings are carried through unchanged).
 *
 * The starred list is capped app-wide at `MAX_FAVOURITES` (per user): adding a
 * *new* id while already at the cap is blocked and the viewer is told to remove
 * some first (a warning toast); removing is always allowed, so nobody is ever
 * stuck with an over-cap list.
 *
 * This is the single source of truth for the starred set across every surface —
 * the posts list + detail, the occasion detail + edit pages, the errand detail
 * page, and the Favourites page all call this, so they never disagree about
 * what is starred or whether the viewer may star at all.
 */
import { useCallback, useMemo } from 'react';
import { useSettings } from '../../context/SettingsContext';
import { useUser } from '../../context/UserContext';
import { useToast } from '../../context/ToastContext';
import { canEdit } from '../../domain/permissions';

/**
 * The app-wide cap on a user's starred items (posts + occasions + errands
 * combined). One shared constant for the whole app — change it here to raise or
 * lower the limit. `useFavourite` enforces it so a user can't add beyond it.
 */
export const MAX_FAVOURITES = 50;

export interface UseFavouriteReturn {
  /** True when the viewer may star at all (editor + "Enable favourites" on). */
  canFavourite: boolean;
  /** Whether a given id is in the viewer's starred list. */
  isFavourite: (id: string) => boolean;
  /** Toggle an id's starred state and persist the full settings blob. */
  toggleFavourite: (id: string) => Promise<void>;
}

export function useFavourite(): UseFavouriteReturn {
  const { settings, saveSettings } = useSettings();
  const { role } = useUser();

  const { toast } = useToast();

  const ids = useMemo(() => settings.favouriteIds ?? [], [settings]);
  const canFavourite = canEdit(role) && Boolean(settings.favouritePostsEnabled);

  const isFavourite = useCallback((id: string) => ids.includes(id), [ids]);

  const toggleFavourite = useCallback(
    (id: string) => {
      const current = settings.favouriteIds ?? [];
      // At the cap and this is a NEW favourite: block the add and tell the viewer
      // to free space first. Removing (the `current.includes(id)` branch below) is
      // always allowed, so an over-cap list can still be trimmed down.
      if (!current.includes(id) && current.length >= MAX_FAVOURITES) {
        toast(
          `You've reached the favourites limit (${MAX_FAVOURITES}). Remove some before adding more.`,
          'warning',
        );
        return Promise.resolve();
      }
      const next = current.includes(id) ? current.filter((x) => x !== id) : [...current, id];
      return saveSettings({ ...settings, favouriteIds: next });
    },
    [settings, saveSettings, toast],
  );

  return { canFavourite, isFavourite, toggleFavourite };
}

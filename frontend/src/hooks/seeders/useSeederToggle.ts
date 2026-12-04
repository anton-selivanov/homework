/**
 * The ADMIN-only 🌱 seeder toggle: add / remove one entity (a post, subject, occasion,
 * quiz, errand or user) to / from the admin's currently active-editable seeder.
 *
 * Mirrors `useFavourite` (a small reusable hook that reads shared state and toggles
 * membership), except the "shared state" here is the *active seeder* (an admin-only
 * surface) rather than the personal settings blob. It loads the active seeder (id + name)
 * once, then its membership set for this kind; `isMember(name)` tells a detail page whether
 * its entity is already captured, and `toggle(id, name)` adds it (capturing its forward
 * closure, keyed by the live entity's id) or removes it (pruning orphaned forward refs, keyed
 * by its stored name) and refreshes membership.
 *
 * `canToggle` is false unless the viewer is an ADMIN with a seeder set as active — for
 * everyone else the 🌱 affordance is not shown at all (the feature is admin-only).
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import { seed as seedApi, type SeederKind } from '../../api/seed';
import type { SeedActive, SeedMembers } from '../../types';
import { useUser } from '../../context/UserContext';
import { useToast } from '../../context/ToastContext';
import { getErrorMessage } from '../../utils/errors';

export interface UseSeederToggleReturn {
  /** True when an ADMIN has a seeder set active (the 🌱 affordance shows). */
  canToggle: boolean;
  /** Whether the entity (by its stored name / title) is currently in the active seeder. */
  isMember: (name: string) => boolean;
  /** Toggle the entity in / out of the active seeder (id addresses add, name addresses remove). */
  toggle: (id: string, name: string) => Promise<void>;
  /** The active seeder's name (for the tooltip), or '' when none is set. */
  seederName: string;
  /** True while a toggle is in flight. */
  busy: boolean;
  /** Re-read the active seeder + its membership (e.g. after the active changed). */
  refetch: () => void;
}

/** The membership list for a kind (the `SeedMembers` field it maps to). */
function listFor(members: SeedMembers, kind: SeederKind): string[] {
  switch (kind) {
    case 'subject':
      return members.subjects;
    case 'user':
      return members.users;
    case 'post':
      return members.posts;
    case 'occasion':
      return members.occasions;
    case 'errand':
      return members.errands;
    case 'quiz':
      return members.quizzes;
  }
}

export function useSeederToggle(kind: SeederKind): UseSeederToggleReturn {
  const { role } = useUser();
  const { toast } = useToast();
  const isAdmin = role === 'ADMIN';

  const [active, setActive] = useState<SeedActive>({ id: null, name: null });
  const [members, setMembers] = useState<SeedMembers | null>(null);
  const [busy, setBusy] = useState(false);
  // A generation counter so a slow response from an earlier load can't clobber a newer one.
  const generation = useRef(0);

  const refetch = useCallback(() => {
    if (!isAdmin) return;
    const gen = ++generation.current;
    seedApi
      .getActive()
      .then((a) => {
        if (gen !== generation.current) return;
        setActive(a);
        if (!a.id) {
          setMembers(null);
          return;
        }
        return seedApi.members(a.id).then((m) => {
          if (gen === generation.current) setMembers(m);
        });
      })
      .catch(() => {
        // Non-admins / network hiccups: no active seeder, nothing to toggle.
        if (gen === generation.current) {
          setActive({ id: null, name: null });
          setMembers(null);
        }
      });
  }, [isAdmin]);

  useEffect(() => {
    refetch();
  }, [refetch]);

  const isMember = useCallback(
    (name: string) => (members ? listFor(members, kind).includes(name) : false),
    [members, kind],
  );

  const toggle = useCallback(
    async (id: string, name: string) => {
      const seederId = active.id;
      if (!seederId || busy) return;
      const seederName = active.name ?? seederId;
      const add = !isMember(name);
      setBusy(true);
      try {
        await seedApi.toggle(seederId, kind, id, name, add);
        // Refresh membership (a remove can also prune forward refs, so re-read the set).
        setMembers(await seedApi.members(seederId));
        toast(add ? `Added to '${seederName}'` : `Removed from '${seederName}'`, 'success');
      } catch (e) {
        toast(getErrorMessage(e, 'Could not update the seeder'), 'error');
      } finally {
        setBusy(false);
      }
    },
    [active, kind, busy, isMember, toast],
  );

  return {
    canToggle: isAdmin && active.id != null,
    isMember,
    toggle,
    seederName: active.name ?? active.id ?? '',
    busy,
    refetch,
  };
}

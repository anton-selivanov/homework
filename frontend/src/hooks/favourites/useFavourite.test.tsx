// @vitest-environment happy-dom
/**
 * Tests for the personal-favourites hook (`useFavourite`).
 *
 * Only the `UserContext` (role) and `SettingsContext` (settings + saveSettings)
 * are mocked — the rest runs real. Covers:
 *   - the `canFavourite` gate (editor role × "Enable favourites" setting),
 *   - the `isFavourite` lookup over the single consolidated `favouriteIds` list,
 *   - that `toggleFavourite` adds / removes an id in that list while carrying
 *     the rest of the settings blob through to `saveSettings`.
 *
 * The starred set is now ONE consolidated list (`favouriteIds`): ids are unique
 * across posts, occasions and errands, so there is no per-kind kind argument.
 *
 * Follows the shared hook-test idiom (see `useComments.test.tsx`): a mutable
 * holder object read lazily by the mocked context, so each test can swap it.
 */
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import type { UserSettings } from '../../types';
import { useFavourite, MAX_FAVOURITES } from './useFavourite';

const userHolder: { user: { id: number; username: string; role: string } | null } = {
  user: { id: 9, username: 'Carol', role: 'EDITOR' },
};

const baseSettings: UserSettings = {
  defaultSubjectId: null,
  layoutColumns: 2,
  showErrandReports: false,
  favouritePostsEnabled: true,
  // One consolidated starred list (post id 7, occasion id 11, errand id 21).
  favouriteIds: ['7', '11', '21'],
};
const settingsHolder: { settings: UserSettings } = { settings: baseSettings };
const saveSettingsMock = vi.fn();
const toastMock = vi.fn();

vi.mock('../../context/UserContext', () => ({
  useUser: () => ({ user: userHolder.user, role: userHolder.user?.role ?? null }),
}));

vi.mock('../../context/SettingsContext', () => ({
  useSettings: () => ({ settings: settingsHolder.settings, saveSettings: saveSettingsMock }),
}));

vi.mock('../../context/ToastContext', () => ({
  useToast: () => ({ toast: toastMock }),
}));

beforeEach(() => {
  vi.resetAllMocks();
  userHolder.user = { id: 9, username: 'Carol', role: 'EDITOR' };
  settingsHolder.settings = { ...baseSettings, favouriteIds: ['7', '11', '21'] };
  saveSettingsMock.mockResolvedValue(undefined);
});

describe('useFavourite — canFavourite gate', () => {
  it('is true for an editor with favourites enabled', () => {
    expect(renderHook(() => useFavourite()).result.current.canFavourite).toBe(true);
  });

  it('is true for an ADMIN with favourites enabled', () => {
    userHolder.user = { id: 1, username: 'alice', role: 'ADMIN' };
    expect(renderHook(() => useFavourite()).result.current.canFavourite).toBe(true);
  });

  it('is false for a READER even when the setting is on', () => {
    userHolder.user = { id: 3, username: 'reader', role: 'READER' };
    expect(renderHook(() => useFavourite()).result.current.canFavourite).toBe(false);
  });

  it('is false for an editor when the setting is off', () => {
    settingsHolder.settings = { ...baseSettings, favouritePostsEnabled: false };
    expect(renderHook(() => useFavourite()).result.current.canFavourite).toBe(false);
  });
});

describe('useFavourite — isFavourite (reads the consolidated list)', () => {
  it('reports starred and non-starred ids from the single list', () => {
    expect(renderHook(() => useFavourite()).result.current.isFavourite('7')).toBe(true); // post
    expect(renderHook(() => useFavourite()).result.current.isFavourite('11')).toBe(true); // occasion
    expect(renderHook(() => useFavourite()).result.current.isFavourite('21')).toBe(true); // errand
    expect(renderHook(() => useFavourite()).result.current.isFavourite('8')).toBe(false);
  });

  it('treats a missing list as "not a favourite"', () => {
    settingsHolder.settings = { ...baseSettings, favouriteIds: undefined };
    expect(renderHook(() => useFavourite()).result.current.isFavourite('7')).toBe(false);
  });
});

describe('useFavourite — toggleFavourite (writes the consolidated list)', () => {
  it('adds an id and carries the rest of the blob through', async () => {
    const { result } = renderHook(() => useFavourite());
    await act(async () => {
      await result.current.toggleFavourite('99');
    });
    expect(saveSettingsMock).toHaveBeenCalledTimes(1);
    expect(saveSettingsMock).toHaveBeenCalledWith(
      expect.objectContaining({ favouriteIds: ['7', '11', '21', '99'] }),
    );
  });

  it('removes an id that is already starred (the rest untouched)', async () => {
    const { result } = renderHook(() => useFavourite());
    await act(async () => {
      await result.current.toggleFavourite('11');
    });
    expect(saveSettingsMock).toHaveBeenCalledWith(
      expect.objectContaining({ favouriteIds: ['7', '21'] }),
    );
  });
});

describe('useFavourite — favourites cap (MAX_FAVOURITES)', () => {
  const atCap = () => Array.from({ length: MAX_FAVOURITES }, (_, i) => String(i));

  it('blocks adding a new id at the cap and notifies the user', async () => {
    settingsHolder.settings = { ...baseSettings, favouriteIds: atCap() };
    const { result } = renderHook(() => useFavourite());
    await act(async () => {
      await result.current.toggleFavourite('999999');
    });
    expect(saveSettingsMock).not.toHaveBeenCalled();
    expect(toastMock).toHaveBeenCalledTimes(1);
    expect(toastMock.mock.calls[0][0]).toContain(String(MAX_FAVOURITES));
    expect(toastMock.mock.calls[0][1]).toBe('warning');
  });

  it('allows adding under the cap (no toast)', async () => {
    settingsHolder.settings = { ...baseSettings, favouriteIds: ['7', '11', '21'] };
    const { result } = renderHook(() => useFavourite());
    await act(async () => {
      await result.current.toggleFavourite('99');
    });
    expect(saveSettingsMock).toHaveBeenCalledTimes(1);
    expect(toastMock).not.toHaveBeenCalled();
  });

  it('always allows removing, even at the cap (no toast)', async () => {
    settingsHolder.settings = { ...baseSettings, favouriteIds: atCap() };
    const { result } = renderHook(() => useFavourite());
    await act(async () => {
      await result.current.toggleFavourite('0'); // id 0 is present → this is a remove
    });
    expect(saveSettingsMock).toHaveBeenCalledTimes(1);
    expect(saveSettingsMock).toHaveBeenCalledWith(
      expect.objectContaining({
        favouriteIds: Array.from({ length: MAX_FAVOURITES - 1 }, (_, i) => String(i + 1)),
      }),
    );
    expect(toastMock).not.toHaveBeenCalled();
  });
});

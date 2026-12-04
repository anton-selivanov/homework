/**
 * State + autosave orchestration for the personal settings page.
 *
 * Pulls the non-UI concerns out of `pages/Settings.tsx` so the page stays
 * presentational (JSX only), mirroring the `useAdminSubjects` pattern.
 * Form state seeds from the shared `SettingsContext` (defaults until the
 * first saved value loads) and saving goes through the provider so every
 * consumer (e.g. the posts page) sees the new defaults immediately.
 *
 * There is no Save button: discrete choices (select / radio / checkbox) save
 * on change, and free text (nickname, items per page) saves on blur — the
 * same optimistic pattern `usePageLayout.setColumns` uses (the UI updates
 * now, the PUT persists in the background, and a banner appears if the server
 * rejects it). `saved` flashes briefly after each successful save as
 * confirmation.
 */
import { useCallback, useEffect, useRef, useState } from 'react';
import { subjects as subjectsApi } from '../../api/subjects';
import type { Subject, UserSettings, NameDisplay } from '../../types';
import { useSettings } from '../../context/SettingsContext';
import { useFetchResource } from '../core/useFetchResource';
import { useFormLifecycle } from '../core/useFormLifecycle';

export interface UseSettingsPageReturn {
  isParent: boolean;
  subjects: Subject[];
  form: UserSettings;
  setDefaultSubjectId: (id: string | null) => void;
  /** Set the list page size (1–100) text locally — no save yet (`savePageSize` persists it). */
  setPageSize: (value: string) => void;
  /**
   * Validate the page size (a whole 1–100; blank clears it back to the app
   * default, 10) and save — call when the field blurs.
   */
  savePageSize: () => void;
  setShowErrandReports: (value: boolean) => void;
  /** Enable / disable the personal favourites feature (editors only). */
  setFavouritePostsEnabled: (value: boolean) => void;
  /** Set how a staff member wants others' names displayed (staff only). */
  setNameDisplay: (value: NameDisplay) => void;
  /** Set the user's own nickname locally (no save yet — `saveNickname` persists it). */
  setNickname: (value: string) => void;
  /** Persist the current form (including the typed nickname) — call when the field blurs. */
  saveNickname: () => void;
  /** True while an autosave PUT is in flight. */
  saving: boolean;
  /** True briefly after a successful autosave (the header "Saved" flash). */
  saved: boolean;
  /** Server-side failure (user-friendly), or `''` when none. */
  error: string;
  /** Dismiss the server error. */
  clearErrors: () => void;
}

export function useSettingsPage(): UseSettingsPageReturn {
  const { isParent, settings, saveSettings } = useSettings();

  // Subject choices: kids only see their own subjects (the backend hides
  // parent subjects from them; the filter is a defensive double-check).
  const { data: rawSubjects } = useFetchResource(() => subjectsApi.getSubjects(), []);
  const subjects = (rawSubjects ?? []).filter((s) => isParent || !s.parent);

  const [form, setForm] = useState<UserSettings>(settings);
  // Seed local form state when the provider's value arrives / changes (e.g.
  // right after one of our own autosaves resolves).
  useEffect(() => {
    setForm(settings);
  }, [settings]);

  const { saving, saveError, clearErrors, executeSave, setValidationError } = useFormLifecycle({
    defaultErrorMessage: 'Failed to save settings',
  });

  // Brief "Saved" confirmation after each successful autosave (replaces the
  // old "Settings saved" banner — one per change would be noise).
  const [saved, setSaved] = useState(false);
  const savedTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  useEffect(
    () => () => {
      if (savedTimer.current) clearTimeout(savedTimer.current);
    },
    [],
  );
  const markSaved = useCallback(() => {
    setSaved(true);
    if (savedTimer.current) clearTimeout(savedTimer.current);
    savedTimer.current = setTimeout(() => setSaved(false), 2000);
  }, []);

  // Autosave one changed field: update the form, then persist the full
  // settings blob (the backend replaces it wholesale). `form` is the current
  // render's value and the patch carries the field just changed, so the
  // payload is complete even under rapid successive changes (e.g. arrow-keying
  // through the radio group).
  const apply = useCallback(
    (patch: Partial<UserSettings>) => {
      setForm((prev) => ({ ...prev, ...patch }));
      void executeSave(() => saveSettings({ ...form, ...patch }), markSaved);
    },
    [form, saveSettings, executeSave, markSaved],
  );

  const setDefaultSubjectId = useCallback(
    (id: string | null) => apply({ defaultSubjectId: id }),
    [apply],
  );
  // Page size (editors only — the page hides it from readers, who are always
  // the app default of 10): free text while typing, validated + saved on blur —
  // the same one-PUT-on-blur pattern the nickname field uses.
  const setPageSize = useCallback((value: string) => {
    setForm((prev) => ({ ...prev, pageSize: value.trim() === '' ? null : Number(value) }));
  }, []);
  const savePageSize = useCallback(() => {
    const size = form.pageSize;
    if (size == null) {
      // Blank = drop the saved value; the lists fall back to the app default (10).
      void executeSave(() => saveSettings({ ...form, pageSize: null }), markSaved);
      return;
    }
    if (!Number.isInteger(size) || size < 1 || size > 100) {
      // Out of range / not a whole number: keep the last saved value, explain why.
      setForm((prev) => ({ ...prev, pageSize: settings.pageSize ?? null }));
      setValidationError('Items per page must be a whole number between 1 and 100.');
      return;
    }
    apply({ pageSize: size });
  }, [apply, executeSave, form, markSaved, saveSettings, setValidationError, settings.pageSize]);
  const setShowErrandReports = useCallback(
    (value: boolean) => apply({ showErrandReports: value }),
    [apply],
  );
  const setFavouritePostsEnabled = useCallback(
    (value: boolean) => apply({ favouritePostsEnabled: value }),
    [apply],
  );
  const setNameDisplay = useCallback(
    (value: NameDisplay) => apply({ nameDisplay: value }),
    [apply],
  );

  // A text field: update locally while typing, then autosave once when the user
  // leaves the field (blur) — one PUT, not one per keystroke. The save carries the
  // full form (the backend replaces settings wholesale), so the nickname (which
  // lives on the account) is persisted alongside the other preferences.
  const setNickname = useCallback((value: string) => {
    setForm((prev) => ({ ...prev, nickname: value }));
  }, []);
  const saveNickname = useCallback(() => {
    void executeSave(() => saveSettings(form), markSaved);
  }, [form, saveSettings, executeSave, markSaved]);

  return {
    isParent,
    subjects,
    form,
    setDefaultSubjectId,
    setPageSize,
    savePageSize,
    setShowErrandReports,
    setFavouritePostsEnabled,
    setNameDisplay,
    setNickname,
    saveNickname,
    saving,
    saved,
    error: saveError,
    clearErrors,
  };
}

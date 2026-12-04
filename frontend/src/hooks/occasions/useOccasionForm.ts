/**
 * Form state + save orchestration for creating / editing an occasion.
 *
 * Pulls the non-UI concerns out of `pages/EditOccasion.tsx` so the page
 * can stay presentational (JSX only). Owns:
 *   - title / description / location / color fields,
 *   - the start/end date-time state (delegated to `useOccasionDateTime`),
 *   - the save flow (create or update via `api/occasion`),
 *   - the `saving` / `saveError` flags.
 *
 * Mirrors the `usePostForm` pattern (form state + submit in a hook, JSX in
 * the page). No router imports — navigation is delegated to the caller via
 * the `onNavigate` callback in options.
 */
import { useState, useCallback, useEffect } from 'react';
import type { Occasion, Subject } from '../../types';
import { occasion } from '../../api/occasion';
import { subjects as subjectsApi } from '../../api/subjects';
import { useOccasionDateTime } from './useOccasionDateTime';
import type { DateTimeField } from '../../utils/timezone';
import { DEFAULT_OCCASION_COLOR } from '../../utils/schedule/scheduleLayout';
import { useFormLifecycle } from '../core/useFormLifecycle';
import type { FormLifecycle } from '../core/useFormLifecycle';
import { useFetchResource } from '../core/useFetchResource';
import { useMediaContent } from '../../context/MediaContentContext';
import type { UsePostMediaManagerReturn } from '../posts/usePostMediaManager';
import { persistContentWithMedia } from '../../services/persistContent';

export interface OccasionFormOptions {
  /** Where to navigate after save/cancel (defaults to `/schedule`). */
  returnTo?: string | null;
  /** Navigation callback provided by the caller (page owns the router). */
  onNavigate: (path: string) => void;
  /** Initial start date (`YYYY-MM-DD`), from query params etc. */
  initialStart?: string;
  /** Initial end date (`YYYY-MM-DD`), from query params etc. */
  initialEnd?: string;
  /** Initial start time, 24-hour `HH:MM` (e.g. `"09:00"`). */
  initialStartTime?: string;
  /** Initial end time, 24-hour `HH:MM` (e.g. `"10:00"`). */
  initialEndTime?: string;
  /**
   * The media manager (pending upload + server CRUD) for the description body,
   * which lives in `MediaContentContext` (the single source of truth shared with
   * the media layer). The host instantiates it inside a `MediaContentProvider`.
   */
  mediaManager: UsePostMediaManagerReturn;
}

export interface UseOccasionFormReturn extends FormLifecycle {
  title: string;
  setTitle: (value: string) => void;
  location: string;
  setLocation: (value: string) => void;
  color: string;
  setColor: (value: string) => void;
  /** Subject id, or `''` when none is selected (required on create). */
  subjectId: string;
  setSubjectId: (value: string) => void;
  subjects: Subject[];
  /** Start / end date-time fields (12-hour form) + patch setters. */
  start: DateTimeField;
  end: DateTimeField;
  updateStart: ReturnType<typeof useOccasionDateTime>['updateStart'];
  updateEnd: ReturnType<typeof useOccasionDateTime>['updateEnd'];
  /** Whether we're editing an existing occasion. */
  isEditing: boolean;
  /** Save handler. Navigates on success via `onNavigate`. */
  handleSave: () => Promise<void>;
  /** Cancel handler. Navigates back via `onNavigate`. */
  handleCancel: () => void;
  /** True while pending media are being uploaded (drives the save button). */
  mediaUploadLoading: boolean;
}

export function useOccasionForm(
  existingOccasion: Occasion | null | undefined,
  options: OccasionFormOptions,
): UseOccasionFormReturn {
  const {
    returnTo,
    onNavigate,
    initialStart,
    initialEnd,
    initialStartTime,
    initialEndTime,
    mediaManager,
  } = options;

  // The description body lives in MediaContentContext (the single source of
  // truth shared with the media layer) — read it back at submit time.
  const { content } = useMediaContent();
  const [mediaUploadLoading, setMediaUploadLoading] = useState(false);
  // Reload the occasion's server-side media when editing (the create flow has
  // no id yet), so the media panel shows the existing items. Mirrors
  // `usePostForm`'s media-reload effect.
  const reloadMedia = mediaManager.server.reload;
  useEffect(() => {
    if (existingOccasion) reloadMedia(existingOccasion.id);
  }, [existingOccasion, reloadMedia]);

  const [title, setTitle] = useState(existingOccasion?.title || '');
  const [location, setLocation] = useState(existingOccasion?.location || '');
  const [color, setColor] = useState(existingOccasion?.color || DEFAULT_OCCASION_COLOR);
  const [subjectId, setSubjectId] = useState<string>(existingOccasion?.subjectId ?? '');

  // Subjects power the required subject picker; a failure here is non-fatal.
  const { data: rawSubjects } = useFetchResource<Subject[]>(() => subjectsApi.getSubjects(), []);
  const subjects = rawSubjects ?? [];

  const { start, end, updateStart, updateEnd, getIsoTimes } = useOccasionDateTime(
    existingOccasion,
    { initialStart, initialEnd, initialStartTime, initialEndTime },
  );

  const { saving, saveError, setValidationError, clearErrors, executeSave } = useFormLifecycle({
    defaultErrorMessage: 'Failed to save occasion',
  });

  const handleSave = useCallback(async () => {
    // Re-entry guard: the top-bar Update button stays active (no `disabled`
    // state), so a fast double click can fire twice — never stack a second
    // save in flight.
    if (saving) return;
    clearErrors();
    if (!title || !start.date || !end.date) return;
    if (subjectId === '') {
      setValidationError('Please select a subject');
      return;
    }

    await executeSave(
      async () => {
        const { startAt, endAt } = getIsoTimes();
        const base = {
          title,
          location,
          startAt,
          endAt,
          color: color || undefined,
          subjectId,
        };
        // The description body (content) is persisted by `persistContentWithMedia`,
        // which uploads any pending media first and rewrites the refs to server
        // URLs before writing the body.
        await persistContentWithMedia({
          id: existingOccasion?.id ?? null,
          content,
          hasPendingMedia: mediaManager.pending.items.length > 0,
          uploadPendingMedia: mediaManager.pending.uploadAll,
          create: (c) => occasion.createOccasion({ ...base, description: c }).then((o) => o.id),
          update: (id, c) => occasion.updateOccasion(id, { ...base, description: c }),
          onUploadProgress: setMediaUploadLoading,
        });
      },
      () => {
        setMediaUploadLoading(false);
        onNavigate(existingOccasion ? returnTo || '/schedule' : '/schedule');
      },
    );
  }, [
    saving,
    title,
    start.date,
    end.date,
    getIsoTimes,
    content,
    location,
    color,
    subjectId,
    existingOccasion,
    returnTo,
    onNavigate,
    clearErrors,
    setValidationError,
    executeSave,
    mediaManager,
    setMediaUploadLoading,
  ]);

  const handleCancel = useCallback(() => {
    onNavigate(returnTo || '/schedule');
  }, [onNavigate, returnTo]);

  return {
    title,
    setTitle,
    location,
    setLocation,
    color,
    setColor,
    subjectId,
    setSubjectId,
    subjects,
    start,
    end,
    updateStart,
    updateEnd,
    saving,
    saveError,
    clearErrors,
    canSave:
      Boolean(title && start.date && end.date && subjectId !== '') &&
      !saving &&
      !mediaUploadLoading,
    isEditing: Boolean(existingOccasion),
    handleSave,
    handleCancel,
    mediaUploadLoading,
  };
}

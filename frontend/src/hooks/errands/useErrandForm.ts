/**
 * Shared form logic for creating and editing an errand.
 *
 * Owns the eight core fields (title, description, kind, dueDate, assignee,
 * subject, isRecurring, recurrenceRule), the picker fetches (staff assignees +
 * subjects), the validation (title always; subject required on create; a 6-field
 * cron when recurring), and the save flow (create vs. update via useFormLifecycle).
 *
 * Used by both the create form (`components/errands/ErrandCreator`) and the edit
 * form (`useErrandDetail`) so the two can never drift. Pages/components stay
 * presentational and just render the returned fields.
 */
import { useState, useCallback, useEffect, useRef } from 'react';
import type { FormEvent } from 'react';
import type { Errand, ErrandKind, UserRef, Subject } from '../../types';
import { errands } from '../../api/errands';
import { users } from '../../api/users';
import { subjects as subjectsApi } from '../../api/subjects';
import { useFetchResource } from '../core/useFetchResource';
import { useFormLifecycle } from '../core/useFormLifecycle';
import type { FormLifecycle } from '../core/useFormLifecycle';
import { useSeedWhenLoaded } from '../core/useSeedWhenLoaded';
import { useMediaContent } from '../../context/MediaContentContext';
import type { UsePostMediaManagerReturn } from '../posts/usePostMediaManager';
import { persistContentWithMedia } from '../../services/persistContent';
import { localToIso, toLocalDateComponents, localDateStr } from '../../utils/timezone';

export interface UseErrandFormOptions {
  /** The errand to edit (update), or `null`/`undefined` to create. */
  errand?: Errand | null;
  /** Called after a successful save (both create and update). */
  onSaved?: () => void;
  /**
   * The media manager (pending upload + server CRUD) for the description body,
   * which lives in `MediaContentContext`. The host instantiates it inside a
   * `MediaContentProvider`.
   */
  mediaManager: UsePostMediaManagerReturn;
}

export interface UseErrandFormReturn extends FormLifecycle {
  // Picker options
  assignees: UserRef[];
  subjects: Subject[];
  // Field state + setters
  title: string;
  setTitle: (value: string) => void;
  kind: ErrandKind;
  setKind: (value: ErrandKind) => void;
  /** Local date string (yyyy-mm-dd) for `<input type="date">`. */
  dueDate: string;
  setDueDate: (value: string) => void;
  assigneeId: number | '';
  setAssigneeId: (value: number | '') => void;
  subjectId: string;
  setSubjectId: (value: string) => void;
  isRecurring: boolean;
  setIsRecurring: (value: boolean) => void;
  recurrenceRule: string;
  setRecurrenceRule: (value: string) => void;
  /** True while pending media are being uploaded (drives the save button). */
  mediaUploadLoading: boolean;
  /** True when editing an existing errand (false = create). */
  isEditing: boolean;
  handleSave: (event?: FormEvent) => void;
  /** Discard unsaved edits — re-seed from `errand` (edit) or reset to create defaults. */
  reset: () => void;
}

export function useErrandForm(options: UseErrandFormOptions): UseErrandFormReturn {
  const { errand, onSaved, mediaManager } = options;
  const isEditing = Boolean(errand);

  // The description body lives in MediaContentContext (the single source of
  // truth shared with the media layer) — seed it on load, read it at submit.
  const { content, setContent } = useMediaContent();
  const [mediaUploadLoading, setMediaUploadLoading] = useState(false);

  // Picker options — a failure is non-fatal (the form still submits).
  const { data: rawAssignees } = useFetchResource<UserRef[]>(() => users.getStaffUsers(), []);
  const assignees = rawAssignees ?? [];
  const { data: rawSubjects } = useFetchResource<Subject[]>(() => subjectsApi.getSubjects(), []);
  const subjects = rawSubjects ?? [];

  // Field state. Create defaults: kind SIMPLE + due date today.
  const [title, setTitle] = useState('');
  const [kind, setKind] = useState<ErrandKind>('SIMPLE');
  // Create: default the due date to today. Edit: seeded below once the errand loads.
  const [dueDate, setDueDate] = useState<string>(() => (errand ? '' : localDateStr()));
  const [assigneeId, setAssigneeId] = useState<number | ''>('');
  const [subjectId, setSubjectId] = useState<string>('');
  const [isRecurring, setIsRecurring] = useState(false);
  const [recurrenceRule, setRecurrenceRule] = useState('');

  // Edit: seed from the errand once it loads (async, so the useState initializers
  // ran with `null`). No-op for create (errand stays null).
  useSeedWhenLoaded(errand, (e) => {
    setTitle(e.title);
    setKind(e.kind);
    setDueDate(e.dueAt ? toLocalDateComponents(e.dueAt).date : '');
    setAssigneeId(e.assigneeId ?? '');
    setSubjectId(e.subjectId ?? '');
    setIsRecurring(e.isRecurring);
    setRecurrenceRule(e.recurrenceRule ?? '');
  });

  // Seed the shared content body from the errand once it loads (edit mode only;
  // create stays empty). Guarded so a later refetch doesn't clobber in-progress
  // edits. Runs in an effect (post-render) — the provider's setter belongs to a
  // different component, so this can't be done in the render-phase seed above.
  const seededContentRef = useRef(false);
  useEffect(() => {
    if (errand && !seededContentRef.current) {
      seededContentRef.current = true;
      setContent(errand.description);
    }
  }, [errand, setContent]);

  // Reload the errand's server-side media when editing (so the panel shows it).
  const reloadMedia = mediaManager.server.reload;
  useEffect(() => {
    if (errand?.id != null) reloadMedia(errand.id);
  }, [errand?.id, reloadMedia]);

  const { saving, saveError, setValidationError, clearErrors, executeSave } = useFormLifecycle({
    defaultErrorMessage: 'Failed to save errand',
  });

  const handleSave = useCallback(
    (event?: FormEvent) => {
      event?.preventDefault();
      if (saving) return;
      const t = title.trim();
      if (!t) {
        setValidationError('Give the errand a title.');
        return;
      }
      if (!isEditing && subjectId === '') {
        setValidationError('Please select a subject.');
        return;
      }
      if (isRecurring) {
        const rule = recurrenceRule.trim();
        if (!rule) {
          setValidationError('A recurrence rule (cron) is required for recurring errands.');
          return;
        }
        if (rule.split(/\s+/).length !== 6) {
          setValidationError(
            'Invalid recurrence rule — expected a 6-field cron (sec min hour day month weekday), e.g. 0 0 8 * * *',
          );
          return;
        }
      }
      setValidationError('');
      void executeSave(
        async () => {
          const payload = {
            title: t,
            kind,
            dueAt: dueDate ? localToIso(dueDate, 0, 0) : undefined,
            assigneeId: assigneeId === '' ? undefined : assigneeId,
            subjectId: subjectId === '' ? undefined : subjectId,
            isRecurring,
            recurrenceRule: isRecurring ? recurrenceRule.trim() : undefined,
          };
          // The description body (content) is persisted by `persistContentWithMedia`,
          // which uploads any pending media first and rewrites the refs to server
          // URLs before writing the body.
          await persistContentWithMedia({
            id: errand?.id ?? null,
            content,
            hasPendingMedia: mediaManager.pending.items.length > 0,
            uploadPendingMedia: mediaManager.pending.uploadAll,
            create: (c) => errands.createErrand({ ...payload, description: c }).then((e) => e.id),
            update: (id, c) => errands.updateErrand(id, { ...payload, description: c }),
            onUploadProgress: setMediaUploadLoading,
          });
        },
        () => {
          setMediaUploadLoading(false);
          onSaved?.();
        },
      );
    },
    [
      saving,
      title,
      isEditing,
      subjectId,
      isRecurring,
      recurrenceRule,
      content,
      kind,
      dueDate,
      assigneeId,
      errand,
      setValidationError,
      executeSave,
      onSaved,
      mediaManager,
      setMediaUploadLoading,
    ],
  );

  const reset = useCallback(() => {
    if (errand) {
      setTitle(errand.title);
      setContent(errand.description);
      setKind(errand.kind);
      setDueDate(errand.dueAt ? toLocalDateComponents(errand.dueAt).date : '');
      setAssigneeId(errand.assigneeId ?? '');
      setSubjectId(errand.subjectId ?? '');
      setIsRecurring(errand.isRecurring);
      setRecurrenceRule(errand.recurrenceRule ?? '');
    } else {
      setTitle('');
      setContent('');
      setKind('SIMPLE');
      setDueDate(localDateStr());
      setAssigneeId('');
      setSubjectId('');
      setIsRecurring(false);
      setRecurrenceRule('');
    }
    clearErrors();
  }, [errand, clearErrors, setContent]);

  return {
    assignees,
    subjects,
    title,
    setTitle,
    kind,
    setKind,
    dueDate,
    setDueDate,
    assigneeId,
    setAssigneeId,
    subjectId,
    setSubjectId,
    isRecurring,
    setIsRecurring,
    recurrenceRule,
    setRecurrenceRule,
    saving,
    saveError,
    clearErrors,
    mediaUploadLoading,
    canSave:
      Boolean(title.trim()) && (isEditing || subjectId !== '') && !saving && !mediaUploadLoading,
    isEditing,
    handleSave,
    reset,
  };
}

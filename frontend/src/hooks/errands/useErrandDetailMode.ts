/**
 * Page-mode controller for the `ErrandDetail` page (`/errands/:id`, EDITOR+).
 *
 * Composes the two existing controllers —
 *   - `useErrandDetail` — load + the task/delete/archive actions;
 *   - `useErrandForm`   — the inline edit form (the same hook `ErrandCreator`
 *     uses for create, so the two can't drift);
 * — and owns the page's local mode state:
 *   - **view/edit** — the body opens in view mode (read-only, like the sealed
 *     view); ✏️ enters edit mode; 💾 saves and returns to it; back discards
 *     unsaved edits (see `handleBack`);
 *   - **sealed preview** — the sealed assignee always sees the sealed view;
 *     the owner (who is not the assignee) can toggle it with 👁 to check the
 *     errand over before handing it off.
 *
 * Keeping this in one hook leaves the page with a single controller and pure
 * JSX — the same "page = view, hook = controller" shape as the other detail
 * pages (cf. `useErrandDetail` composing `useErrandTasks` /
 * `useConfirmDelete` / `useErrandArchive`).
 */
import { useCallback, useState } from 'react';
import { useUser } from '../../context/UserContext';
import { canPreviewSealedErrand, isSealedErrandAssignee } from '../../domain/permissions';
import { useBack } from '../core/useBack';
import { useErrandDetail } from './useErrandDetail';
import type { UseErrandDetailReturn } from './useErrandDetail';
import { useErrandForm } from './useErrandForm';
import type { UseErrandFormReturn } from './useErrandForm';
import type { UsePostMediaManagerReturn } from '../posts/usePostMediaManager';

export interface UseErrandDetailModeOptions {
  id: string | undefined;
  /** Navigation callback (the page owns the router). Used to leave on delete. */
  onNavigate: (path: string) => void;
  /**
   * The media manager for the inline edit form's description body (which lives
   * in `MediaContentContext`). The page instantiates it inside a
   * `MediaContentProvider` and passes it in.
   */
  mediaManager: UsePostMediaManagerReturn;
}

export interface UseErrandDetailModeReturn extends UseErrandDetailReturn {
  /** The inline edit form — the full shared `useErrandForm` return (render with `<ErrandForm form={form} />`). */
  form: UseErrandFormReturn;
  /** Edit-mode flag (the body opens in view mode; the page's `key={id}` remounts it on errand change). */
  editing: boolean;
  setEditing: (value: boolean) => void;
  /** True when the sealed view renders (the assignee, or the owner previewing). */
  sealing: boolean;
  /** True only when the owner is previewing the sealed view (never the real assignee). */
  ownerPreviewing: boolean;
  /** True when the owner (not also the assignee) may toggle the sealed preview. */
  canPreviewSealed: boolean;
  /** The owner-preview flag (drives the sealed view when `canPreviewSealed`). */
  previewSealed: boolean;
  setPreviewSealed: (value: boolean) => void;
  /** "you" (the real assignee) or the assignee's name (owner preview). */
  sealedFor: string;
  /** The subject's own color, resolved from the form's subjects list (the badge), or `undefined`. */
  subjectColor?: string;
  /** Progress-bar percent (0–100). */
  progressPercent: number;
  /** Progress label ("1/2 tasks", or "3/4 questions" for a QUIZ errand). */
  progressLabel: string;
  /** Back = discard unsaved edits, then go back through history (see `useBack`). */
  handleBack: () => void;
}

export function useErrandDetailMode(
  options: UseErrandDetailModeOptions,
): UseErrandDetailModeReturn {
  const { user } = useUser();
  const { id, onNavigate, mediaManager } = options;

  // Load + the task/delete/archive actions (re-exposed in full below).
  const detail = useErrandDetail({ id, onNavigate });
  const { refetch } = detail;
  const errand = detail.errand;

  // The inline edit form — the same hook `ErrandCreator` uses for create.
  // Saving refetches the errand and returns to view mode.
  const [editing, setEditing] = useState(false);
  const handleSaved = useCallback(() => {
    refetch();
    setEditing(false);
  }, [refetch]);
  const form = useErrandForm({ errand, onSaved: handleSaved, mediaManager });
  const { reset: resetForm } = form;

  // The owner "view as assignee" preview toggle.
  const [previewSealed, setPreviewSealed] = useState(false);

  // Back = leave and undo: discard any unsaved edits, then go back through
  // the browser history — so a visit reached from search (or anywhere else)
  // returns there. Only with no history (page opened directly) does it fall
  // back to the errands list. (Same `useBack` pattern as PostDetail.)
  const goBack = useBack('/errands');
  const handleBack = useCallback(() => {
    resetForm();
    goBack();
  }, [resetForm, goBack]);

  // Sealed rules (single-sourced in `domain/permissions`): the sealed
  // assignee always sees the sealed view; the owner (not the assignee) can
  // preview it. The server stays the source of truth (403 on mutations).
  const isAssigneeView = isSealedErrandAssignee(errand, user);
  const canPreviewSealed = canPreviewSealedErrand(errand, user);
  const ownerPreviewing = previewSealed && canPreviewSealed;
  const sealing = isAssigneeView || ownerPreviewing;
  const sealedFor = isAssigneeView ? 'you' : (errand?.assigneeName ?? 'the assignee');

  // The subject badge's background is the subject's own color (from the
  // subjects list the edit-form hook already loads); the CSS default applies
  // when there is no parseable color.
  const subjectColor =
    errand?.subjectId != null
      ? form.subjects.find((s) => s.id === errand.subjectId)?.color
      : undefined;

  // One computation site for the progress bar (the page and the sealed view
  // both render `ErrandInfoBar` from these).
  const progressPercent = Math.round((errand?.progress ?? 0) * 100);
  const completedCount = errand ? errand.tasks.filter((t) => t.done).length : 0;
  const lastSub = errand?.quiz?.lastSubmission;
  const quizCorrect = lastSub ? Math.round(lastSub.score * lastSub.totalCount) : 0;
  const quizTotal = lastSub?.totalCount ?? 0;
  const progressLabel =
    errand?.kind === 'QUIZ'
      ? `${quizCorrect}/${quizTotal} questions`
      : `${completedCount}/${errand?.tasks.length ?? 0} tasks`;

  return {
    ...detail,
    form,
    editing,
    setEditing,
    sealing,
    ownerPreviewing,
    canPreviewSealed,
    previewSealed,
    setPreviewSealed,
    sealedFor,
    subjectColor,
    progressPercent,
    progressLabel,
    handleBack,
  };
}

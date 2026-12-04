/**
 * State + data orchestration for the New Post page (`/posts/new`, EDITOR+).
 *
 * Thin composition over three narrow slices (each independently testable):
 *   - `useHabitPrefill`   — the `?habitErrand=<id>` deep link (Habit Proof);
 *   - `useParentPrefill`  — the `?parent=kind:id` deep link (a comment);
 *   - the subjects fetch  — powers the editor's subject select.
 *
 * The page stays thin and presentational, mirroring `usePostDetailPage` (the
 * same "page = view, hook = controller" convention as the rest of the app).
 */
import { useCallback } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { subjects as subjectsApi } from '../../api/subjects';
import type { Subject } from '../../types';
import { useFetchResource } from '../core/useFetchResource';
import { useBack } from '../core/useBack';
import { useUser } from '../../context/UserContext';
import { canEdit } from '../../domain/permissions';
import { entityPath } from '../../utils/entityNav';
import { useHabitPrefill } from './useHabitPrefill';
import { useParentPrefill } from './useParentPrefill';

export interface UsePostNewPageReturn {
  /** True when deep-linked from a HABIT errand (creating a "Habit Proof" post). */
  isHabit: boolean;
  /** The form's heading ("Habit Proof", "Comment", or "New Post"). */
  heading: string;
  /** Whether the current user may create posts (EDITOR+). */
  editable: boolean;
  /** Back navigation (previous screen, or the posts list). */
  handleBack: () => void;
  /** Subject options for the editor's select. */
  subjects: Subject[];
  /** True while any required fetch (subjects, and the deep-link entity) is in flight. */
  loading: boolean;
  loadError: Error | null;
  refetch: () => void;
  /** Pre-fill the editor's title (habit-proof / comment only). */
  defaultTitle?: string;
  /** Pre-fill the editor's subject (habit-proof / comment only). */
  defaultSubjectId?: string;
  /** Pre-fill the editor's content (habit-proof / comment only). */
  initialContent: string;
  /** After a successful create: wire the habit completion (if habit) and navigate. */
  handleSuccess: (createdPostId: string | null) => void;
}

export function usePostNewPage(): UsePostNewPageReturn {
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { role } = useUser();
  const editable = canEdit(role);

  // Deep-link pre-fills (independent slices; the habit errand wins over the
  // parent link when both are present, as before).
  const habitErrandId = searchParams.get('habitErrand');
  const habit = useHabitPrefill(habitErrandId, navigate);
  const parent = useParentPrefill(searchParams, editable);

  const handleBack = useBack();

  // Subjects power the editor's select; only EDITOR+ can create, so gate on that.
  const {
    data: rawSubjects,
    loading: subjectsLoading,
    error: subjectsError,
    refetch: refetchSubjects,
  } = useFetchResource<Subject[]>(() => subjectsApi.getSubjects(), [], { enabled: editable });

  const loading =
    subjectsLoading || (habit.isHabit && habit.loading) || (parent.hasParent && parent.loading);
  const loadError =
    subjectsError ??
    (habit.isHabit ? habit.error : null) ??
    (parent.hasParent ? parent.error : null);
  const { refetch: refetchHabit } = habit;
  const { refetch: refetchParent } = parent;
  const refetch = useCallback(() => {
    refetchSubjects();
    if (habit.isHabit) refetchHabit();
    if (parent.hasParent) refetchParent();
  }, [habit.isHabit, parent.hasParent, refetchSubjects, refetchHabit, refetchParent]);

  // Editor pre-fill — the habit errand wins over the parent link when both are set.
  const defaultTitle = habit.defaultTitle ?? (parent.hasParent ? parent.defaultTitle : undefined);
  const defaultSubjectId = habit.defaultSubjectId ?? parent.defaultSubjectId;
  const initialContent = habit.initialContent || (parent.hasParent ? parent.initialContent : '');

  const handleSuccess = useCallback(
    (createdPostId: string | null) => {
      if (habitErrandId == null) {
        // Plain new post (or comment): navigate to it (or home if no id).
        navigate(createdPostId != null ? entityPath('post', createdPostId) : '/');
        return;
      }
      // Habit proof: complete the habit, then land on the errand (the slice owns
      // the fallback to the new post / home when completing it fails).
      habit.completeAndNavigate(createdPostId);
    },
    [habitErrandId, navigate, habit],
  );

  return {
    isHabit: habit.isHabit,
    heading: habit.isHabit ? 'Habit Proof' : parent.hasParent ? 'Comment' : 'New Post',
    editable,
    handleBack,
    subjects: rawSubjects ?? [],
    loading,
    loadError,
    refetch,
    defaultTitle,
    defaultSubjectId,
    initialContent,
    handleSuccess,
  };
}

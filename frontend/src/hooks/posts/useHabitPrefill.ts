/**
 * The `?habitErrand=<id>` deep-link pre-fill for the New Post page
 * (`/posts/new`, from a HABIT errand's "log a proof" flow).
 *
 * Loads the habit errand and derives the editor's defaults (the
 * "<title> — <date>" title, the errand's subject, the `[Errand](...)` first
 * line of content), plus the create-success flow: complete the habit, then
 * land on the errand (falling back to the new post / home when completing
 * fails).
 */
import { useCallback } from 'react';
import type { Errand } from '../../types';
import { errands } from '../../api/errands';
import { useFetchResource } from '../core/useFetchResource';
import { entityPath } from '../../utils/entityNav';
import { formatLongDate } from '../../utils/timezone';

export interface UseHabitPrefillReturn {
  /** True when deep-linked from a HABIT errand (creating a "Habit Proof" post). */
  isHabit: boolean;
  /** The loaded habit errand (null until the fetch resolves / when absent). */
  habitErrand: Errand | null;
  /** True while the habit-errand fetch is in flight. */
  loading: boolean;
  /** Error from the habit-errand fetch, if any. */
  error: Error | null;
  /** Re-fetch the habit errand. */
  refetch: () => void;
  /** Pre-fill the editor's title ("<title> — <date>"), when deep-linked. */
  defaultTitle?: string;
  /** Pre-fill the editor's subject (the errand's subject), when deep-linked. */
  defaultSubjectId?: string;
  /** Pre-fill the editor's content (the `[Errand](...)` link), when deep-linked. */
  initialContent: string;
  /** After a successful create: wire the habit completion and navigate. */
  completeAndNavigate: (createdPostId: string | null) => void;
}

export function useHabitPrefill(
  habitErrandId: string | null,
  navigate: (path: string) => void,
): UseHabitPrefillReturn {
  const isHabit = habitErrandId != null && habitErrandId !== '';

  const {
    data: habitErrand,
    loading,
    error,
    refetch,
  } = useFetchResource<Errand | null>(
    async () => (!habitErrandId ? null : ((await errands.getErrandById(habitErrandId)) ?? null)),
    [habitErrandId],
    { enabled: isHabit },
  );

  const defaultTitle = habitErrand ? `${habitErrand.title} — ${formatLongDate()}` : undefined;
  const defaultSubjectId = habitErrand?.subjectId;
  const initialContent = habitErrand ? `[Errand](${entityPath('errand', habitErrand.id)})\n\n` : '';

  /**
   * Complete the habit, then land on it. If completing it fails, still land
   * somewhere sensible (the new post, or home).
   */
  const completeAndNavigate = useCallback(
    (createdPostId: string | null) => {
      if (!habitErrandId) return;
      errands
        .completeHabit(habitErrandId, createdPostId ?? undefined)
        .then(() => navigate(entityPath('errand', habitErrandId)))
        .catch(() => navigate(createdPostId != null ? entityPath('post', createdPostId) : '/'));
    },
    [habitErrandId, navigate],
  );

  return {
    isHabit,
    habitErrand,
    loading,
    error,
    refetch,
    defaultTitle,
    defaultSubjectId,
    initialContent,
    completeAndNavigate,
  };
}

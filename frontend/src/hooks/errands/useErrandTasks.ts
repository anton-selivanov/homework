/**
 * State + actions for a SIMPLE errand's task checklist (toggle / add / remove /
 * weight / proof links).
 *
 * Narrow-slice companion to `useErrandDetail`: owns the task input state, the
 * in-flight "adding" guard, the shared task error channel (`useActionError`),
 * and the six task actions. `useErrandDetail` composes it (and re-exposes its
 * members) so the detail page keeps one controller and this slice stays
 * testable on its own.
 */
import { useState, useCallback } from 'react';
import type { FormEvent } from 'react';
import { errands } from '../../api/errands';
import type { Errand, ErrandTask } from '../../types';
import { useActionError } from '../core/useActionError';

export interface UseErrandTasksOptions {
  /** The loaded errand (null before the fetch resolves / when not found). */
  errand: Errand | null;
  /** Reload the errand after a successful mutation. */
  refetch: () => void;
}

export interface UseErrandTasksReturn {
  taskText: string;
  setTaskText: (value: string) => void;
  adding: boolean;
  taskError: string;
  dismissTaskError: () => void;
  toggleTask: (task: ErrandTask) => Promise<void>;
  removeTask: (task: ErrandTask) => Promise<void>;
  addTask: (event: FormEvent) => void;
  /** Update a task's weight (>= 1) — commits a partial update; a no-op when unchanged. */
  updateTaskWeight: (task: ErrandTask, weight: number) => Promise<void>;
  /** Link an existing post as a task's proof. */
  linkTaskProof: (task: ErrandTask, postId: string) => Promise<void>;
  /** Remove a task's linked proof (done state is left as-is). */
  unlinkTaskProof: (task: ErrandTask) => Promise<void>;
}

export function useErrandTasks({ errand, refetch }: UseErrandTasksOptions): UseErrandTasksReturn {
  // All task actions share one error channel.
  const [taskText, setTaskText] = useState('');
  const [adding, setAdding] = useState(false);
  const {
    error: taskError,
    clear: dismissTaskError,
    run: runTask,
  } = useActionError('Could not update the task');

  const toggleTask = useCallback(
    async (task: ErrandTask) => {
      if (!errand) return;
      await runTask(async () => {
        await errands.toggleTask(errand.id, task.id, { done: !task.done });
        refetch();
      });
    },
    [errand, runTask, refetch],
  );

  const removeTask = useCallback(
    async (task: ErrandTask) => {
      if (!errand) return;
      await runTask(async () => {
        await errands.deleteTask(errand.id, task.id);
        refetch();
      });
    },
    [errand, runTask, refetch],
  );

  const addTask = useCallback(
    (event: FormEvent) => {
      event.preventDefault();
      if (!errand) return;
      const text = taskText.trim();
      if (!text || adding) return;
      setAdding(true);
      void (async () => {
        const ok = await runTask(async () => {
          await errands.addTask(errand.id, text);
          refetch();
        }, 'Could not add the task');
        if (ok) setTaskText('');
        setAdding(false);
      })();
    },
    [errand, adding, taskText, runTask, refetch],
  );

  const updateTaskWeight = useCallback(
    async (task: ErrandTask, weight: number) => {
      if (!errand) return;
      const w = Number.isFinite(weight) && weight >= 1 ? Math.trunc(weight) : 1;
      if (w === (task.weight ?? 1)) return; // no-op — skip the round-trip
      await runTask(async () => {
        await errands.toggleTask(errand.id, task.id, { weight: w });
        refetch();
      });
    },
    [errand, runTask, refetch],
  );

  const linkTaskProof = useCallback(
    async (task: ErrandTask, postId: string) => {
      if (!errand) return;
      await runTask(async () => {
        await errands.linkTaskProof(errand.id, task.id, postId);
        refetch();
      }, 'Could not link the proof');
    },
    [errand, runTask, refetch],
  );

  const unlinkTaskProof = useCallback(
    async (task: ErrandTask) => {
      if (!errand) return;
      await runTask(async () => {
        await errands.unlinkTaskProof(errand.id, task.id);
        refetch();
      }, 'Could not remove the proof');
    },
    [errand, runTask, refetch],
  );

  return {
    taskText,
    setTaskText,
    adding,
    taskError,
    dismissTaskError,
    toggleTask,
    removeTask,
    addTask,
    updateTaskWeight,
    linkTaskProof,
    unlinkTaskProof,
  };
}

import type { FormEvent } from 'react';
import { useState, useCallback } from 'react';
import { useActionError } from './useActionError';

interface FormLifecycleOptions {
  /** Default error message used by useActionError. */
  defaultErrorMessage?: string;
}

/**
 * The shared surface every form hook returns, so a page can drive any of them
 * the same way: `saving` on the save button, `canSave` for `disabled`,
 * `saveError` in the error banner, `handleSave` on submit/click, `clearErrors`
 * to dismiss.
 *
 * The form hooks that conform: `usePostForm`, `useOccasionForm`,
 * `useErrandForm`, `useQuizForm`, `useQuizQuestionEdit` (and the
 * detail/controller variants that re-expose a form — `useQuizDetail`).
 * `useEditSubject`, `useAdminSubjects` and `useEditUser` follow the same shape.
 *
 * Declaring the contract once and having each hook's return `extend` it turns
 * the previously prose-only "shared contract" (see `hooks/README.md`) into a
 * compile-time invariant: a new form hook that forgets one of these members no
 * longer type-checks against a consumer that expects a `FormLifecycle`.
 *
 * Members are the *common core*. Domain extras — `isEditing`, `reset`, and
 * each form's own field state — stay on the individual `UseXxxReturn`
 * interfaces.
 */
export interface FormLifecycle {
  /** True while a save is in flight. */
  saving: boolean;
  /** True when the form is valid and not already saving — wire to the save button's `disabled`. */
  canSave: boolean;
  /** User-friendly failure message (local validation or server error), `''` when none. */
  saveError: string;
  /**
   * Validates then persists. Works as `<form onSubmit={handleSave}>` or a
   * top-bar `onClick={() => handleSave()}` — the event is optional and
   * `preventDefault()` is called only when one is passed.
   */
  handleSave: (event?: FormEvent) => void;
  /** Dismiss the save and/or validation errors. */
  clearErrors: () => void;
}

export interface UseFormLifecycleReturn {
  /** Whether a save request is currently in flight. */
  saving: boolean;
  /** Local validation message (set before a save attempt), or `''` when none. */
  validationError: string;
  /** Set the local validation message (`''` clears it). */
  setValidationError: (message: string) => void;
  /** Merged "save failed" message — local validation, else the action error. */
  saveError: string;
  /** Dismiss the local validation + action errors. */
  clearErrors: () => void;
  /**
   * Wraps an async action with saving state and error handling.
   *
   * @param action The async operation to perform.
   * @param onSuccess Callback executed if the action succeeds.
   */
  executeSave: (action: () => Promise<void>, onSuccess?: () => void) => Promise<void>;
}

/**
 * Base hook for a form submission's lifecycle: `saving` state, local
 * validation errors, action error handling (via `useActionError`), and success
 * callbacks.
 *
 * Form hooks destructure it as:
 *
 * ```ts
 * const { saving, saveError, setValidationError, clearErrors, executeSave } =
 *   useFormLifecycle({ defaultErrorMessage: 'Failed to save post' });
 * ```
 *
 * and expose `saveError` (validation OR server error) as their single failure
 * string — the `FormLifecycle` contract's error member.
 */
export function useFormLifecycle(options: FormLifecycleOptions = {}): UseFormLifecycleReturn {
  const [saving, setSaving] = useState(false);
  const [validationError, setValidationError] = useState('');
  const { error, clear, run } = useActionError(options.defaultErrorMessage || 'An error occurred');

  const clearErrors = useCallback(() => {
    setValidationError('');
    clear();
  }, [clear]);

  const executeSave = useCallback(
    async (action: () => Promise<void>, onSuccess?: () => void): Promise<void> => {
      setSaving(true);
      try {
        const success = await run(action);
        if (success) {
          onSuccess?.();
        }
      } finally {
        setSaving(false);
      }
    },
    [run],
  );

  return {
    saving,
    validationError,
    setValidationError,
    saveError: validationError || error,
    clearErrors,
    executeSave,
  };
}

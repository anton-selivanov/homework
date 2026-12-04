/**
 * Small stateful idiom for surfacing an in-flight action's failure to the user.
 *
 * Centralizes the in-flight action-failure idiom used wherever an action
 * (save, delete, add) can fail. It owns the `useState('')` + `try/catch` +
 * `console.error` + `getErrorMessage` triplet so each call site reads as a
 * single line (the full hook catalog + call sites live in `hooks/README.md` —
 * e.g. post / occasion / errand / quiz saves and media delete).
 *
 * Call sites therefore read as a single line:
 *
 * ```ts
 * const action = useActionError('Failed to save');
 * // ...
 * action.run(() => api.save().then(refetch));
 * {action.error && <InlineBanner tone="error" message={action.error} onDismiss={action.clear} />}
 * ```
 *
 * `run` does NOT throw — it stores a user-friendly message on `error` and
 * resolves. This lets the consumer own the banner's visibility. A fresh
 * `run()` call clears any previous error.
 */
import { useCallback, useState } from 'react';
import { getErrorMessage } from '../../utils/errors';

export interface UseActionErrorReturn {
  /** The current error message, or `''` when no failure is pending. */
  error: string;
  /** Dismiss the current error (e.g. from the banner's close button). */
  clear: () => void;
  /**
   * Run an async action. Resolves with `true` on success (clearing any prior
   * error), or `false` on failure (storing a user-friendly message on
   * `error`). Never throws — the consumer owns how to react.
   */
  run: (action: () => Promise<unknown>, fallbackMessage?: string) => Promise<boolean>;
}

export function useActionError(defaultFallback: string = 'Action failed'): UseActionErrorReturn {
  const [error, setError] = useState('');

  const clear = useCallback(() => setError(''), []);

  const run = useCallback(
    async (action: () => Promise<unknown>, fallbackMessage?: string): Promise<boolean> => {
      setError('');
      try {
        await action();
        return true;
      } catch (err) {
        console.error('Action failed:', err);
        setError(getErrorMessage(err, fallbackMessage ?? defaultFallback));
        return false;
      }
    },
    [defaultFallback],
  );

  return { error, clear, run };
}

/**
 * "Confirm → run an async delete → react on success" flow shared by every
 * delete-confirmation surface.
 *
 * Wraps `useFormLifecycle` (reusing the single "run an async action" idiom)
 * and adds the confirm dialog's open state + request/cancel, so a page or hook
 * only has to supply *what* to delete and *what to do* on success.
 *
 * `canDelete` gates both opening the dialog and confirming (e.g. the row must
 * be loaded first); `onSuccess` runs after a successful delete (navigate,
 * refetch, …). `dismissError` clears the failure banner; `confirm` is the
 * dialog's open state (drive the `<ConfirmDialog>` render from it).
 */
import { useState, useCallback } from 'react';
import { useFormLifecycle } from './useFormLifecycle';

export interface UseConfirmDeleteOptions {
  /** Run the actual delete. Throws on failure (surfaced via `deleteError`). */
  onDelete: () => Promise<unknown>;
  /** Optional: run after a successful delete. */
  onSuccess?: () => void;
  /** When false, the dialog can't be opened/confirmed. Defaults to `true`. */
  canDelete?: boolean;
  /** Banner message shown if the delete fails. */
  defaultErrorMessage?: string;
}

export interface UseConfirmDeleteReturn {
  /** Confirm dialog open state (drives the `<ConfirmDialog>` render). */
  confirm: boolean;
  /** Open the confirm dialog (no-op when `canDelete` is false). */
  request: () => void;
  /** Close the confirm dialog. */
  cancel: () => void;
  /** Confirm: run `onDelete`, then `onSuccess`; failure via `deleteError`. */
  confirmDelete: () => Promise<void>;
  /** Whether the delete is currently in flight. */
  deleting: boolean;
  /** Failure message, or `''` when none. */
  deleteError: string;
  /** Dismiss the failure banner. */
  dismissError: () => void;
}

export function useConfirmDelete({
  onDelete,
  onSuccess,
  canDelete = true,
  defaultErrorMessage = 'Delete failed',
}: UseConfirmDeleteOptions): UseConfirmDeleteReturn {
  const [confirm, setConfirm] = useState(false);
  const {
    saving: deleting,
    saveError: deleteError,
    clearErrors,
    executeSave,
  } = useFormLifecycle({
    defaultErrorMessage,
  });

  const request = useCallback(() => {
    if (canDelete) setConfirm(true);
  }, [canDelete]);

  const cancel = useCallback(() => setConfirm(false), []);

  const confirmDelete = useCallback(async () => {
    if (!canDelete) return;
    await executeSave(
      async () => {
        await onDelete();
      },
      () => {
        setConfirm(false);
        onSuccess?.();
      },
    );
  }, [canDelete, executeSave, onDelete, onSuccess]);

  return {
    confirm,
    request,
    cancel,
    confirmDelete,
    deleting,
    deleteError,
    dismissError: clearErrors,
  };
}

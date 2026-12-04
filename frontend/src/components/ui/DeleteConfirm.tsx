/**
 * Delete confirmation dialog — the destructive delete pattern shared by every
 * surface that deletes an entity (post, occasion, errand, quiz, question,
 * comment, subject).
 *
 * Wraps `ConfirmDialog` with the fixed delete defaults so callers only
 * supply the variable parts: the entity name, the question text, and the
 * handlers. The "This cannot be undone." suffix is appended automatically.
 *
 * Renders nothing when `open` is `false` (replaces the `{open && <…/>}`
 * guard that was duplicated at every call site).
 */
import ConfirmDialog from './ConfirmDialog';

export interface DeleteConfirmProps {
  /** When `false`, renders nothing. Defaults to `true`. */
  open?: boolean;
  /** The entity kind for the dialog title, e.g. "Post" → "Delete Post". */
  entity: string;
  /**
   * The confirmation question (without the "This cannot be undone." suffix,
   * which is appended automatically).
   */
  message: string;
  onConfirm: () => void;
  onCancel: () => void;
}

export default function DeleteConfirm({
  open = true,
  entity,
  message,
  onConfirm,
  onCancel,
}: DeleteConfirmProps) {
  if (!open) return null;

  return (
    <ConfirmDialog
      title={`Delete ${entity}`}
      message={`${message} This cannot be undone.`}
      confirmLabel="Delete"
      cancelLabel="Cancel"
      variant="destructive"
      onConfirm={onConfirm}
      onCancel={onCancel}
    />
  );
}

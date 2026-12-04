/**
 * The canonical form action row — the "Cancel + Save" footer that the editor
 * forms used to each hand-roll with their own `.actions` CSS (the post editor
 * kept a local `.cancelBtn` and the errand form fought the cascade with
 * `!important`). One shared row now owns the layout:
 *
 *   - right-aligned, `nowrap`, 10px gap,
 *   - Cancel is the canonical `ui/Button` (tone `secondary` — the neutral
 *     "Cancel"), so it can't drift from the dialog / editor cancels,
 *   - the primary action (a `ui/Button` with `type="submit"`) is passed as
 *     `children`, so the caller still owns its label / loading state.
 *
 * `className` is the escape hatch for host-specific chrome (e.g. the post
 * editor's sticky mobile bar). Presentational only, like `Button` — it never
 * touches form state.
 */
import type { ReactNode } from 'react';
import Button from './Button';
import styles from './FormActions.module.css';

export interface FormActionsProps {
  /** The cancel action — when set, renders the canonical secondary "Cancel". */
  onCancel?: () => void;
  /** The cancel button label (default "Cancel"). */
  cancelLabel?: string;
  /** Disable the cancel control (e.g. while the form is saving). */
  cancelDisabled?: boolean;
  /** Extra class on the cancel button (layout tweaks, e.g. `flex: 1`). */
  cancelClassName?: string;
  /** The primary action (a `ui/Button` with `type="submit"`). */
  children: ReactNode;
  /** Extra class on the row (e.g. a sticky mobile action bar). */
  className?: string;
}

export default function FormActions({
  onCancel,
  cancelLabel = 'Cancel',
  cancelDisabled = false,
  cancelClassName,
  children,
  className,
}: FormActionsProps) {
  return (
    <div className={[styles.actions, className].filter(Boolean).join(' ')}>
      {onCancel && (
        <Button
          variant="secondary"
          type="button"
          className={cancelClassName}
          onClick={onCancel}
          disabled={cancelDisabled}
        >
          {cancelLabel}
        </Button>
      )}
      {children}
    </div>
  );
}

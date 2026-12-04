/**
 * Presentational toast primitives (state lives in `context/ToastProvider`):
 *   - `Toast`        a single notice: a tone icon, the message, and an optional "×".
 *   - `ToastViewport` the fixed, top-center stack of live toasts.
 *
 * Both exports are components (no non-component exports), so this file
 * satisfies `react-refresh/only-export-components`. Tones are styled with the
 * design tokens in the co-located `Toast.module.css` (see `styles/tokens.css`).
 */
import styles from './Toast.module.css';
import type { ToastItem, ToastKind } from '../../context/ToastContext';

/** A short leading glyph per tone (the app uses emoji glyphs rather than an icon lib). */
const TONE_ICON: Record<ToastKind, string> = {
  info: '\u{2139}\uFE0F',
  success: '\u2705',
  warning: '\u26A0\uFE0F',
  error: '\u26D4',
};

/** Tone → CSS class (explicit map so it is safe against the CSS-module typing). */
const TONE_CLASS: Record<ToastKind, string> = {
  info: styles.info,
  success: styles.success,
  warning: styles.warning,
  error: styles.error,
};

interface ToastProps {
  kind: ToastKind;
  message: string;
  onDismiss?: () => void;
}

export function Toast({ kind, message, onDismiss }: ToastProps) {
  return (
    <div className={`${styles.toast} ${TONE_CLASS[kind]}`} role="status">
      <span className={styles.icon} aria-hidden="true">
        {TONE_ICON[kind]}
      </span>
      <span className={styles.message}>{message}</span>
      {onDismiss && (
        <button type="button" className={styles.dismiss} aria-label="Dismiss" onClick={onDismiss}>
          &times;
        </button>
      )}
    </div>
  );
}

interface ToastViewportProps {
  toasts: ToastItem[];
  onDismiss: (id: number) => void;
}

export function ToastViewport({ toasts, onDismiss }: ToastViewportProps) {
  if (toasts.length === 0) return null;
  return (
    <div className={styles.viewport} role="region" aria-label="Notifications" aria-live="polite">
      {toasts.map((t) => (
        <Toast key={t.id} kind={t.kind} message={t.message} onDismiss={() => onDismiss(t.id)} />
      ))}
    </div>
  );
}

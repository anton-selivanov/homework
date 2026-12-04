/**
 * Inline, in-flow notification for a just-happened action — the single
 * primitive for both an action **failure** (`tone="error"`) and an action
 * **success** (`tone="success"`). Consolidates the former `ActionErrorBanner`
 * and `SuccessBanner`, which were the same control painted two colors.
 *
 * - `tone="error"`   → red, `role="alert"` (an assertive ARIA live region).
 *   Pairs with `useActionError`.
 * - `tone="success"` → green, `role="status"` (a polite ARIA live region).
 *
 * The `onDismiss` "×" only renders when supplied, so a purely informational
 * banner can omit it. The colors and border-radius come from the design tokens
 * (`styles/tokens.css`) and match `Toast`, so inline banners and toasts read as
 * the same visual family.
 */
import styles from './InlineBanner.module.css';

interface InlineBannerProps {
  /** User-facing message text. */
  message: string;
  /** Semantic tone; drives the color and the ARIA role. */
  tone: 'error' | 'success';
  /** When supplied, renders a "×" dismiss button that calls this. */
  onDismiss?: () => void;
  /** Extra class (e.g. a page-specific margin tweak). */
  className?: string;
}

/** Explicit tone → class map (safe against the CSS-module typing). */
const TONE_CLASS: Record<InlineBannerProps['tone'], string> = {
  error: styles.error,
  success: styles.success,
};

export default function InlineBanner({ message, tone, onDismiss, className }: InlineBannerProps) {
  const classes = [styles.banner, TONE_CLASS[tone], className].filter(Boolean).join(' ');
  return (
    <div className={classes} role={tone === 'error' ? 'alert' : 'status'}>
      <span className={styles.text}>{message}</span>
      {onDismiss && (
        <button type="button" className={styles.dismiss} aria-label="Dismiss" onClick={onDismiss}>
          &times;
        </button>
      )}
    </div>
  );
}

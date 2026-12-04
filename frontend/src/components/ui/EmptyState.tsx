/**
 * The shared "nothing here yet" / "that item is gone" block — one component
 * for both the empty state (a list / detail view with no items yet) and the
 * not-found state (a detail / edit page whose target no longer exists). The
 * empty / not-found counterpart to `ResourceState` (loading / error). One look
 * for "empty" and "not found" across the whole app: an optional glyph, the
 * message, and an optional action (e.g. a `Button` CTA). `variant` picks the
 * padding / type scale. Replaces the per-page `<p className={styles.empty}>…</p>`
 * / `<p className={styles.notFound}>…</p>` blocks that had drifted (and the
 * separate `NotFoundState` component, which is now `variant="notFound"`).
 */
import type { ReactNode } from 'react';
import styles from './EmptyState.module.css';

export type EmptyStateVariant = 'empty' | 'notFound';

export interface EmptyStateProps {
  /** Optional glyph shown above the message (an emoji or icon node). */
  icon?: ReactNode;
  /** The empty / not-found message. */
  message: ReactNode;
  /** Optional action (e.g. a `Button` CTA) shown below the message. */
  action?: ReactNode;
  /**
   * `'empty'` (default) — the compact "no items yet" look. `'notFound'` — the
   * roomier "that item is gone" look for detail / edit pages (the former
   * `NotFoundState`).
   */
  variant?: EmptyStateVariant;
  /** Extra class (layout tweaks, e.g. extra padding). */
  className?: string;
}

export default function EmptyState({
  icon,
  message,
  action,
  variant = 'empty',
  className,
}: EmptyStateProps) {
  const base = variant === 'notFound' ? styles.notFound : styles.empty;
  const classes = [base, className].filter(Boolean).join(' ');
  return (
    <div className={classes}>
      {icon != null && (
        <span className={styles.icon} aria-hidden="true">
          {icon}
        </span>
      )}
      <p>{message}</p>
      {action != null && <div className={styles.action}>{action}</div>}
    </div>
  );
}

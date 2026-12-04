/**
 * The canonical button primitive: one shared shape with three tones
 * (`primary` / `secondary` / `danger`), rendered either as a native `<button>`
 * or, when `to` is set, as a router `<Link>`.
 *
 * This is the single source of truth for the app's CTA look — every "Save /
 * Add / Create", the dialog confirm, and the "Write proof" link route through
 * here so they can't drift (see `Button.module.css`). Pass `type="submit"`
 * for the form's primary action (with `loading` / `loadingLabel`) — this is
 * the same pattern a former `SubmitButton` wrapper used to encode.
 */
import { Link } from 'react-router-dom';
import type { ReactNode } from 'react';
import styles from './Button.module.css';

export type ButtonVariant = 'primary' | 'secondary' | 'danger' | 'ghost';
export type ButtonSize = 'md' | 'sm';

export interface ButtonProps {
  /** The tone (default `primary`). `ghost` is the quiet "Clear / Reset / Retry" text button. */
  variant?: ButtonVariant;
  /** Size (default `md`); `sm` is the compact inline/toolbar tier. */
  size?: ButtonSize;
  /** Native-button type (default `button`; ignored when `to` is set). */
  type?: 'button' | 'submit';
  /** Render as a router link (overrides the native button). */
  to?: string;
  /** Click handler (native-button form). */
  onClick?: () => void;
  /** Disable the control. */
  disabled?: boolean;
  /** Show `loadingLabel` and disable while `true`. */
  loading?: boolean;
  /** Label shown while loading (default `Loading…`). */
  loadingLabel?: string;
  /** aria-label (when the visible label is ambiguous, e.g. an icon-only label). */
  ariaLabel?: string;
  /** Native-button `title`. */
  title?: string;
  /** Focus the control on mount (used for a dialog's default action). */
  autoFocus?: boolean;
  /** Extra class (layout tweaks, e.g. `flex: 1`). */
  className?: string;
  /** The button label. */
  children: ReactNode;
}

const variantClass: Record<ButtonVariant, string> = {
  primary: styles.primary,
  secondary: styles.secondary,
  danger: styles.danger,
  ghost: styles.ghost,
};

const sizeClass: Record<ButtonSize, string | undefined> = {
  md: undefined,
  sm: styles.sm,
};

export default function Button({
  variant = 'primary',
  size = 'md',
  type = 'button',
  to,
  onClick,
  disabled = false,
  loading = false,
  loadingLabel = 'Loading…',
  ariaLabel,
  title,
  autoFocus,
  className,
  children,
}: ButtonProps) {
  const classes = [styles.btn, variantClass[variant], sizeClass[size], className]
    .filter(Boolean)
    .join(' ');
  const label = loading ? loadingLabel : children;

  if (to != null) {
    // Link form: can't take a `disabled` attribute, so expose it as aria-disabled.
    return (
      <Link
        to={to}
        className={classes}
        aria-disabled={disabled || undefined}
        aria-label={ariaLabel}
      >
        {label}
      </Link>
    );
  }

  return (
    <button
      type={type}
      className={classes}
      disabled={disabled || loading}
      onClick={onClick}
      aria-label={ariaLabel}
      title={title}
      autoFocus={autoFocus}
    >
      {label}
    </button>
  );
}

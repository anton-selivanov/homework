/**
 * A small, accessible icon (emoji / inline `<svg>`) action button — the
 * "✏️ edit / 🗑️ delete / 💾 save" control that was previously hand-rolled as
 * `<button className={iconBtn}>` in each detail and list surface.
 *
 * Centralises the shared concerns so they live in one place:
 *   - consistent sizing + a 44px mobile touch target,
 *   - hover / active / focus-visible / disabled states,
 *   - `label` drives BOTH `aria-label` and the `title` tooltip (accessibility),
 *   - `type="button"` by default, so it never accidentally submits a form.
 *
 * `tone="inverse"` is for dark top bars (a white-on-dark hover); the default is
 * a light surface. The icon itself is the caller's concern (an emoji or svg).
 */
import type { ReactNode } from 'react';
import styles from './IconButton.module.css';

interface IconButtonProps {
  /** The icon to show (an emoji or an inline `<svg>`). */
  icon: ReactNode;
  /** Accessible name; sets both `aria-label` and the `title` tooltip. */
  label: string;
  /**
   * Optional handler — a real `<button>` may have none (e.g. an inert action).
   * Receives the click event so a caller can `preventDefault` / `stopPropagation`
   * (e.g. an archive button inside a `<Link>` card that must not navigate).
   */
  onClick?: (e: React.MouseEvent<HTMLButtonElement>) => void;
  disabled?: boolean;
  /** Form role; defaults to `"button"` so it never submits a surrounding form. */
  type?: 'button' | 'submit';
  /**
   * Native `form` attribute: the id of a form to associate with, so a
   * `type="submit"` button can submit a form it is not nested inside (e.g. a
   * top-bar 💾 for an editor card below it).
   */
  form?: string;
  /** `"inverse"` for dark top bars (white-on-dark hover). */
  tone?: 'default' | 'inverse';
  /** Extra class to merge in (rarely needed). */
  className?: string;
}

export default function IconButton({
  icon,
  label,
  onClick,
  disabled = false,
  type = 'button',
  form,
  tone = 'default',
  className,
}: IconButtonProps) {
  const classes = [styles.iconBtn, tone === 'inverse' ? styles.iconBtnDark : undefined, className]
    .filter(Boolean)
    .join(' ');

  return (
    <button
      type={type}
      className={classes}
      onClick={onClick}
      disabled={disabled}
      form={form}
      title={label}
      aria-label={label}
    >
      {icon}
    </button>
  );
}

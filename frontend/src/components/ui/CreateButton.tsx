/**
 * The shared "create" icon button: a domain glyph (📄 / 🧩 / 👤 / 📚 / 📋 / 💡)
 * with a small blue "+" badge — the single "new X" affordance that was
 * copy-pasted (with its own `.createBtn` / `.createIcon` / `.plusBadge` CSS)
 * across the Posts, Quizzes, Users, Subjects, Errands and Quiz-detail surfaces.
 *
 * Presentational only, per the `ui/` conventions (React + CSS Module, no
 * app-specific imports): the caller supplies the glyph and the action.
 * Navigation callers pass `onClick={() => navigate('/…')}` (like the PageHeader back control),
 * so the primitive never imports react-router.
 *
 * `active` renders the quiet "close" (✕) state for a create form that is
 * currently open (the ErrandList "New errand" ⇄ "Close" toggle).
 */
import type { ReactNode } from 'react';
import styles from './CreateButton.module.css';

export interface CreateButtonProps {
  /** The create glyph (an emoji or an inline `<svg>`), e.g. `'\u{1F4C4}\uFE0F'`. */
  icon: ReactNode;
  /** Accessible name; sets both `aria-label` and the `title` tooltip (e.g. "New post"). */
  label: string;
  /** The action to run. `ui/` primitives stay router-free, so navigate here. */
  onClick?: () => void;
  /** `type` for a `<form>`-less button (default `"button"` so it never submits). */
  type?: 'button' | 'submit';
  /**
   * When `true`, show the "close" (✕) state instead of the glyph + badge —
   * for a create form that is already open (e.g. the ErrandList toggle).
   */
  active?: boolean;
  /** Accessible name for the `active` (close) state. Defaults to `"Close"`. */
  activeLabel?: string;
  /** Show the small blue "+" badge. Defaults to `true`. */
  plusBadge?: boolean;
  /**
   * `"inverse"` is for dark top bars (e.g. the schedule header's gradient):
   * a light glyph and a translucent-white hover — mirroring `IconButton`'s
   * `tone="inverse"`. The default is a light surface.
   */
  tone?: 'default' | 'inverse';
  /** Extra class on the root (e.g. a caller-specific mobile-hide rule). */
  className?: string;
}

export default function CreateButton({
  icon,
  label,
  onClick,
  type = 'button',
  active = false,
  activeLabel = 'Close',
  plusBadge = true,
  tone = 'default',
  className,
}: CreateButtonProps) {
  const name = active ? activeLabel : label;
  const classes = [styles.btn, tone === 'inverse' ? styles.inverse : undefined, className]
    .filter(Boolean)
    .join(' ');

  return (
    <button type={type} className={classes} onClick={onClick} title={name} aria-label={name}>
      {active ? (
        <span className={styles.close} aria-hidden="true">
          {'\u2715'}
        </span>
      ) : (
        <span className={styles.icon} aria-hidden="true">
          {icon}
          {plusBadge && <span className={styles.plusBadge}>+</span>}
        </span>
      )}
    </button>
  );
}

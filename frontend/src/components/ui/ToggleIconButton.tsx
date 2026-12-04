/**
 * An icon toggle button — a square ghost control that carries an
 * `aria-pressed` state and a two-state icon. This is the "⚑ show errand
 * auto-reports" and "💬 show comment posts" switch on the posts + search
 * pages, and the "🗄️ show archived" switch on the errands list.
 *
 * Centralises what was previously re-styled — and re-fought against the leaked
 * global `button` element rules — in `PostsControlPanel`, `Search` and
 * `ErrandList`:
 *   - consistent 36px sizing + a 44px mobile touch target,
 *   - a hover halo + a `:focus-visible` ring,
 *   - `aria-pressed` + a `title`/`aria-label` that swaps on/off wording,
 *   - two on/off visual models — `tone="flag"` (a text glyph lit grey→green,
 *     color-driven) and `tone="dim"` (an emoji greyscaled→full, filter-driven) —
 *     plus an optional diagonal slash drawn while the toggle is OFF, and a `size`
 *     (`md` 24px / `sm` 18px) so a compact row — the Search domain chips — can
 *     share the exact same look.
 *
 * (The plain, non-state `ui/IconButton` is for one-shot actions — this is the
 * stateful sibling.)
 */
import type { ReactNode } from 'react';
import styles from './ToggleIconButton.module.css';

export type ToggleTone = 'flag' | 'dim';

export interface ToggleIconButtonProps {
  /** The icon to show (a text glyph like ⚑ or an emoji like 💬). */
  icon: ReactNode;
  /** Accessible name shown when the toggle is OFF (not pressed). */
  labelOff: string;
  /** Accessible name shown when the toggle is ON (pressed). */
  labelOn: string;
  /** Whether the toggle is currently in the ON state (`aria-pressed`). */
  pressed: boolean;
  /** Toggles the state. */
  onToggle: () => void;
  /**
   * The on/off visual model. `"flag"` is a color-driven text glyph (muted grey
   * OFF, lit green ON); `"dim"` is a filter-driven emoji (greyscaled OFF, full
   * colour ON). Defaults to `"dim"`.
   */
  tone?: ToggleTone;
  /** Draw a diagonal slash through the icon while OFF (e.g. "comments hidden"). */
  slashWhenOff?: boolean;
  /** Icon glyph size: `md` (default, 24px) or `sm` (18px — the Search domain chips). */
  size?: 'md' | 'sm';
  /** Inert + faded while true (e.g. an in-flight toggle); defaults to `false`. */
  disabled?: boolean;
  /** Extra class to merge in (rarely needed). */
  className?: string;
}

export default function ToggleIconButton({
  icon,
  labelOff,
  labelOn,
  pressed,
  onToggle,
  tone = 'dim',
  slashWhenOff = false,
  size = 'md',
  disabled = false,
  className,
}: ToggleIconButtonProps) {
  const stateClass =
    tone === 'flag'
      ? pressed
        ? styles.flagActive
        : styles.flagOff
      : pressed
        ? styles.dimActive
        : styles.dimOff;
  const classes = [
    styles.toggle,
    stateClass,
    slashWhenOff && !pressed ? styles.slash : undefined,
    size === 'sm' ? styles.sm : undefined,
    className,
  ]
    .filter(Boolean)
    .join(' ');
  const label = pressed ? labelOn : labelOff;

  return (
    <button
      type="button"
      className={classes}
      onClick={onToggle}
      disabled={disabled}
      aria-pressed={pressed}
      title={label}
      aria-label={label}
    >
      <span className={styles.icon} aria-hidden="true">
        {icon}
      </span>
    </button>
  );
}

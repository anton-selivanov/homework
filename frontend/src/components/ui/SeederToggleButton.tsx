/**
 * The shared admin 🌱 seeder toggle: add / remove one entity (a post, subject, occasion,
 * quiz, errand or user) to / from the admin's currently active-editable seeder.
 *
 * A <em>stateful</em> icon toggle — built on the canonical `ToggleIconButton` with the
 * `dim` model, so the sprout reads clearly OFF (greyscaled + faded — "not captured") vs
 * ON (full colour — "captured into the seeder"), and carries `aria-pressed`. That is what
 * makes the on/off state visible at a glance (a plain `IconButton` only swapped the label).
 *
 * Admin-only in practice: callers only render it when `useSeederToggle` reports
 * `canToggle` (an ADMIN with an active-editable seeder), so it is invisible to everyone
 * else.
 */
import ToggleIconButton from './ToggleIconButton';

interface SeederToggleButtonProps {
  /** Whether this entity is currently in the active seeder (the ON state). */
  isMember: boolean;
  /** Toggle this entity in / out of the active seeder. */
  onToggle: () => void;
  /** The active seeder's name (for the tooltip), e.g. "My seeder". */
  seederName?: string;
  /** In-flight (the toggle call is pending) — the button is inert + faded. */
  disabled?: boolean;
}

export default function SeederToggleButton({
  isMember,
  onToggle,
  seederName = 'the active seeder',
  disabled,
}: SeederToggleButtonProps) {
  return (
    <ToggleIconButton
      icon={'\u{1F331}'}
      tone="dim"
      pressed={isMember}
      labelOn={`Remove from '${seederName}'`}
      labelOff={`Add to '${seederName}'`}
      onToggle={onToggle}
      disabled={disabled}
    />
  );
}

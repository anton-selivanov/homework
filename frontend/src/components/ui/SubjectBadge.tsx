/**
 * A pill for a subject's name. When a hex `color` is supplied, the pill is
 * painted in that color with auto-picked readable text (see
 * `utils/subjectColor`); otherwise it keeps the caller's fallback swatch from
 * `className`.
 *
 * Replaces the copy-pasted "resolve the subject color → `readableTextOn` →
 * inline `background`/`color`" block that used to be duplicated across the
 * ErrandDetail / ErrandList / QuizList pages. Each page keeps its own
 * default (no-color) look by passing its existing badge class.
 */
import styles from './SubjectBadge.module.css';
import { readableTextOn } from '../../utils/subjectColor';

interface SubjectBadgeProps {
  /** The subject's display name (the pill's text). */
  name: string;
  /**
   * The subject's hex color. When present and parseable it paints the pill;
   * when absent or unparseable the `className` (or base) fallback shows.
   */
  color?: string | null;
  /** The caller's base/fallback badge style (each page keeps its own default). */
  className?: string;
}

export default function SubjectBadge({ name, color, className }: SubjectBadgeProps) {
  const textColor = color ? readableTextOn(color) : undefined;
  return (
    <span
      className={className ?? styles.badge}
      style={color && textColor ? { background: color, color: textColor } : undefined}
    >
      {name}
    </span>
  );
}

/**
 * A small labelled pill (glyph + text) — the shared "kind badge" for flagging
 * a card's provenance among otherwise identical cards (⚑ auto-generated
 * report, 💬 comment). Replaces the hand-rolled `.reportBadge` spans that were
 * copy-pasted across `PostCard` and `SearchResultCard`.
 *
 * `SubjectBadge` remains the subject-specific pill (auto-coloured by the
 * subject's own color); this is the generic, fixed-tone pill.
 */
import type { ReactNode } from 'react';
import styles from './Badge.module.css';

export type BadgeTone = 'info' | 'neutral';

export interface BadgeProps {
  /** Glyph shown before the label (an emoji or icon node). */
  icon?: ReactNode;
  /** The visible label text. */
  label: ReactNode;
  /** `title` tooltip (also the accessible description context). */
  title?: string;
  /** `info` = blue (default, the post-card look); `neutral` = grey. */
  tone?: BadgeTone;
  /** Extra class (layout tweaks). */
  className?: string;
}

export default function Badge({ icon, label, title, tone = 'info', className }: BadgeProps) {
  const classes = [styles.badge, styles[tone], className].filter(Boolean).join(' ');
  return (
    <span className={classes} title={title}>
      {icon != null && (
        <span className={styles.icon} aria-hidden="true">
          {icon}
        </span>
      )}
      {label}
    </span>
  );
}

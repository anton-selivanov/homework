/**
 * The shared "write a comment / reply" composer — the textarea plus the
 * Clear (🗑️) + submit (💬) action row.
 *
 * Previously this block was copy-pasted in `CommentSection` (the new-comment
 * form) and `CommentThread` (the reply form), so the action row could drift
 * between the two. One component now owns the markup; each host still supplies
 * its state and the `onClear` side effects (the new-comment clear also dismisses
 * the post error, the reply clear also closes the reply form).
 *
 * Presentational only (the `ui/`/`comments` convention — no data fetching, no
 * business logic): the host keeps the surrounding `<form>`/wrapper and any
 * error banner, and passes its submit handler in.
 */
import type { RefObject } from 'react';
import IconButton from '../ui/IconButton';
import styles from './CommentComposer.module.css';

interface CommentComposerProps {
  /** The controlled comment / reply text. */
  value: string;
  /** Called with the new string value (not the event), matching the app's field idiom. */
  onChange: (value: string) => void;
  /** The placeholder shown in the textarea. */
  placeholder: string;
  /** The submit action's label (e.g. "Post comment" / "Send"). */
  submitLabel: string;
  /** The label shown while `submitting` (e.g. "Posting…" / "Sending…"). */
  submittingLabel?: string;
  /** True while the post / reply request is in flight. */
  submitting?: boolean;
  /** The host's submit handler. */
  onSubmit: () => void;
  /** The host's clear handler (clears the text + any host-side side effects). */
  onClear: () => void;
  /** Accessible name for the textarea (e.g. "Comment text" / "Reply"). */
  ariaLabel?: string;
  /** Focus the textarea (the reply form focuses it on open). */
  textareaRef?: RefObject<HTMLTextAreaElement | null>;
  /** Compact sizing for the smaller reply card. */
  compact?: boolean;
  /** Extra class on the wrapper. */
  className?: string;
}

export default function CommentComposer({
  value,
  onChange,
  placeholder,
  submitLabel,
  submittingLabel,
  submitting = false,
  onSubmit,
  onClear,
  ariaLabel,
  textareaRef,
  compact = false,
  className,
}: CommentComposerProps) {
  return (
    <div className={`${styles.composer} ${className ?? ''}`.trim()}>
      <textarea
        ref={textareaRef}
        className={`${styles.textarea} ${compact ? styles.compact : ''}`.trim()}
        placeholder={placeholder}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        aria-label={ariaLabel}
      />
      <div className={styles.actions}>
        <IconButton icon={'\u{1F5D1}\uFE0F'} label="Clear" onClick={onClear} />
        {value.trim() !== '' && (
          <IconButton
            icon={'\u{1F4AC}'}
            label={submitting ? (submittingLabel ?? 'Sending…') : submitLabel}
            onClick={onSubmit}
            disabled={submitting}
          />
        )}
      </div>
    </div>
  );
}

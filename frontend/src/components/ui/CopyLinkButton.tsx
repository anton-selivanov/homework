/**
 * Copy the relative app path (e.g. `/posts/45`, `/errands/123`, or
 * `/schedule/occasion?occasionId=4`) to the clipboard — for pasting into a
 * markdown cross-reference in another post, errand, or occasion:
 * `[⚑ Title](/errands/123)`.
 *
 * Wraps the shared `ui/IconButton` (the same way `FavouriteButton` does) so it
 * inherits the one icon-button look — sizing, hover / focus-visible, and the
 * 44px mobile touch target. The only things it adds are the 🔗→✓ "copied" icon
 * state and the clipboard logic.
 */
import { useEffect, useState } from 'react';
import IconButton from './IconButton';

interface CopyLinkButtonProps {
  /** The relative path to copy, e.g. `/posts/45`. */
  path: string;
  /** Accessible name (defaults to "Copy link"). */
  title?: string;
}

export default function CopyLinkButton({
  path,
  title = 'Copy link for cross-references',
}: CopyLinkButtonProps) {
  const [copied, setCopied] = useState(false);

  useEffect(() => {
    if (!copied) return;
    const t = window.setTimeout(() => setCopied(false), 1500);
    return () => window.clearTimeout(t);
  }, [copied]);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(path);
      setCopied(true);
    } catch {
      // Clipboard unavailable (e.g. insecure context) — select-free fallback:
      // prompt with the path so the user can copy it manually.
      window.prompt('Copy this link path:', path);
    }
  };

  return <IconButton icon={copied ? '✓' : '🔗'} label={title} onClick={() => void handleCopy()} />;
}

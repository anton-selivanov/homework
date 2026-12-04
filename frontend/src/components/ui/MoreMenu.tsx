/**
 * A quiet "more" (⋯) button that opens a small popover menu of actions.
 *
 * Use it to tuck secondary actions (e.g. Edit / Delete on a card) behind a
 * single, low-key dot button so the list reads as content first, actions
 * second. One trigger replaces a row of always-visible icon buttons.
 *
 * Accessible by default (WAI-ARIA "menu" pattern):
 *   - the trigger is a real `<button>` with `aria-haspopup="menu"` + `aria-expanded`,
 *   - the popup is `role="menu"` and each choice is `role="menuitem"`,
 *   - opening moves focus to the first item; `Escape` / outside press close it
 *     and return focus to the trigger; Arrow ↑/↓ + Home/End walk the items.
 *
 * Presentational only — it owns no data and imports nothing app-specific
 * (just React + a CSS module), per the `ui/` conventions.
 */
import { useEffect, useRef, useState, type ReactNode } from 'react';
import styles from './MoreMenu.module.css';

export interface MoreMenuItem {
  /** Icon shown before the label (an emoji or an inline `<svg>`). */
  icon: ReactNode;
  /** Visible + accessible label. */
  label: string;
  /** Runs when the item is chosen (the menu closes first, then this fires). */
  onClick: () => void;
  /** Destructive action — renders in the danger color (e.g. Delete). */
  destructive?: boolean;
}

interface MoreMenuProps {
  /** The choices shown in the popover, top to bottom. */
  items: MoreMenuItem[];
  /** Accessible name for the trigger + menu. Defaults to "More options". */
  label?: string;
  /** The trigger glyph. Defaults to the horizontal ellipsis "⋯". */
  trigger?: ReactNode;
  /** Extra class to merge onto the wrapper (rarely needed). */
  className?: string;
}

export default function MoreMenu({
  items,
  label = 'More options',
  trigger = '⋯',
  className,
}: MoreMenuProps) {
  const [open, setOpen] = useState(false);
  const rootRef = useRef<HTMLDivElement>(null);
  const triggerRef = useRef<HTMLButtonElement>(null);
  const menuRef = useRef<HTMLDivElement>(null);

  // While open: focus the first item, close on outside press / Escape, and let
  // Arrow / Home / End walk the items. Listeners live on `document` so a press
  // anywhere outside the menu dismisses it.
  useEffect(() => {
    if (!open) return;

    const itemEls = () =>
      Array.from(menuRef.current?.querySelectorAll<HTMLElement>('[role="menuitem"]') ?? []);
    itemEls()[0]?.focus();

    const onPointerDown = (e: MouseEvent) => {
      if (!rootRef.current?.contains(e.target as Node)) setOpen(false);
    };
    const onKeyDown = (e: KeyboardEvent) => {
      const els = itemEls();
      if (els.length === 0) return;
      const idx = els.indexOf(document.activeElement as HTMLElement);

      switch (e.key) {
        case 'Escape':
          setOpen(false);
          triggerRef.current?.focus();
          break;
        case 'ArrowDown':
          e.preventDefault();
          els[(idx + 1 + els.length) % els.length].focus();
          break;
        case 'ArrowUp':
          e.preventDefault();
          els[(idx - 1 + els.length) % els.length].focus();
          break;
        case 'Home':
          e.preventDefault();
          els[0].focus();
          break;
        case 'End':
          e.preventDefault();
          els[els.length - 1].focus();
          break;
      }
    };

    document.addEventListener('mousedown', onPointerDown);
    document.addEventListener('keydown', onKeyDown);
    return () => {
      document.removeEventListener('mousedown', onPointerDown);
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [open]);

  const choose = (item: MoreMenuItem) => {
    setOpen(false);
    triggerRef.current?.focus();
    item.onClick();
  };

  const classes = [styles.root, className].filter(Boolean).join(' ');

  return (
    <div className={classes} ref={rootRef}>
      <button
        ref={triggerRef}
        type="button"
        className={styles.trigger}
        aria-haspopup="menu"
        aria-expanded={open}
        aria-label={label}
        title={label}
        onClick={() => setOpen((v) => !v)}
      >
        <span className={styles.triggerIcon} aria-hidden="true">
          {trigger}
        </span>
      </button>

      {open && (
        <div ref={menuRef} className={styles.menu} role="menu" aria-label={label}>
          {items.map((item) => (
            <button
              key={item.label}
              type="button"
              role="menuitem"
              className={`${styles.item} ${item.destructive ? styles.itemDestructive : ''}`}
              onClick={() => choose(item)}
            >
              <span className={styles.itemIcon} aria-hidden="true">
                {item.icon}
              </span>
              <span className={styles.itemLabel}>{item.label}</span>
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

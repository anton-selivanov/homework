/**
 * The shared page header — the one top bar every list and edit page uses,
 * instead of each page hand-rolling its own `.header`/`.topBar` + `.pageTitle`.
 *
 * Four layouts:
 *   - `'center'` (default) — the 3-column grid the admin + edit pages use:
 *     `[back + slot] · title · [actions]`, title centred.
 *   - `'spread'` — the flex space-between row: `[back + slot] · title · [actions]`.
 *   - `'detail'` — the detail views (post / occasion / quiz / errand):
 *     `[back + slot] · title · [actions]` where the title *grows* to fill the
 *     space between the side clusters and centres.
 *   - `'list'` — the top-level list pages (no back button): `title · [toolbar] ·
 *     [actions]`, title left, an optional centred filter toolbar, actions right.
 *
 * The right-hand actions are a slot (`children`) so each page keeps its own
 * CreateButton / Save / Cancel / filter group without this component knowing
 * about it. Presentational only: the page supplies the back action (when there
 * is one) and the controls, per the `ui/` conventions.
 */
import type { ReactNode } from 'react';
import styles from './PageHeader.module.css';

export interface PageHeaderProps {
  /** The page title (rendered as an `<h1>`), e.g. "Users". */
  title: ReactNode;
  /** Optional — the ← back button at the far left (the page's `navigate(...)` /
   *  `goBack`). Omit for top-level pages that have nowhere to go back to. */
  onBack?: () => void;
  /** Accessible name for the back button, e.g. "Back to Admin". */
  backAriaLabel?: string;
  /** The control beside the back button (the layout-columns selector, a subject
   *  picker, …) — the `'center'` / `'spread'` layouts only. */
  leadingSlot?: ReactNode;
  /** Optional — a one-line subtitle under the title (e.g. Settings). */
  subtitle?: ReactNode;
  /** Optional — a toolbar in the centre (e.g. the list-page filter row) — the
   *  `'list'` layout only. */
  toolbar?: ReactNode;
  /** `'center'` (default) or `'spread'` — the back-button list + edit pages.
   *  `'detail'` — the detail views: the title grows to fill the space between
   *  the side clusters and centres. `'list'` — the top-level list pages (no back
   *  button, title left, centred toolbar). */
  layout?: 'center' | 'spread' | 'detail' | 'list';
  /** The right-hand action group (CreateButton / Save / Cancel / filters …). */
  children?: ReactNode;
  /** Extra class on the `<header>`. */
  className?: string;
}

export default function PageHeader({
  title,
  subtitle,
  onBack,
  backAriaLabel,
  leadingSlot,
  toolbar,
  children,
  layout = 'center',
  className,
}: PageHeaderProps) {
  const titleBlock = (
    <div className={styles.titleBlock}>
      <h1 className={styles.title}>{title}</h1>
      {subtitle ? <p className={styles.subtitle}>{subtitle}</p> : null}
    </div>
  );

  // 'list' — the top-level list pages: title (left) · toolbar (centre) · actions
  // (right). No back button. A flex space-between row that wraps on narrow
  // screens, matching the list pages' own header rows.
  if (layout === 'list') {
    return (
      <header className={`${styles.header} ${styles.list} ${className ?? ''}`.trim()}>
        {titleBlock}
        {toolbar ? <div className={styles.toolbar}>{toolbar}</div> : null}
        {children ? <div className={styles.actions}>{children}</div> : null}
      </header>
    );
  }

  // 'center' / 'spread' — the back-button list + edit pages: [back + slot] ·
  // title · actions.
  return (
    <header className={`${styles.header} ${styles[layout]} ${className ?? ''}`.trim()}>
      {(onBack || leadingSlot) && (
        <div className={styles.leading}>
          {onBack && (
            <button
              type="button"
              className={styles.backBtn}
              onClick={onBack}
              aria-label={backAriaLabel ?? 'Go back'}
            >
              <svg
                width="16"
                height="16"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
                aria-hidden="true"
              >
                <path d="M19 12H5" />
                <path d="M12 19l-7-7 7-7" />
              </svg>
            </button>
          )}
          {leadingSlot}
        </div>
      )}
      {titleBlock}
      {children ? <div className={styles.actions}>{children}</div> : null}
    </header>
  );
}

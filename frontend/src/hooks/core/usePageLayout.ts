/**
 * The user's shared page layout (Settings → "Layout columns"): the column
 * count lists render at, the shared max content width that implies, and an
 * optimistic setter that persists the choice back to the user's settings so
 * it applies app-wide immediately.
 *
 * Mobile (≤768px, the shared `MOBILE_QUERY`) always collapses to 1 column —
 * multi-column lists are unusable on a phone — and keeps the narrow reading
 * width via `maxWidthForColumns`.
 *
 * Usage: a page calls this once and spreads `style` onto its container; list
 * pages also feed `columns` to `MasonryGrid`; detail pages feed it to
 * `detailSplitColumns` / their form's field grid; and every one of them
 * renders a `LayoutColumnsSelect` wired to `setColumns`.
 */
import { useCallback, useEffect, useMemo, useState } from 'react';
import type { CSSProperties } from 'react';
import { useSettings } from '../../context/SettingsContext';
import { useIsMobile } from './useMediaQuery';
import { clampColumns, MIN_COLUMNS, maxWidthForColumns } from '../../utils/layout';

export interface PageLayout {
  /** Effective column count: the setting (1–4), forced to 1 on mobile. */
  columns: number;
  /** The shared max content width (px) for the current column count. */
  maxWidth: number;
  /** Inline style `{ maxWidth }` — spread onto a page/container element. */
  style: CSSProperties;
  /** Change the column count: applies locally at once and saves it to settings. */
  setColumns: (columns: number) => void;
}

export function usePageLayout(): PageLayout {
  const { settings, saveSettings } = useSettings();
  const isMobile = useIsMobile();

  // Local mirror of the saved preference: it seeds from the context (defaults
  // until the first load) and re-syncs whenever the context value moves — so a
  // change made on the Settings page reaches every page, and a change made
  // here (via setColumns) round-trips through the provider as a no-op.
  const [columns, setColumnsLocal] = useState(() => clampColumns(settings.layoutColumns));
  useEffect(() => {
    setColumnsLocal(clampColumns(settings.layoutColumns));
  }, [settings.layoutColumns]);

  const setColumns = useCallback(
    (next: number) => {
      const value = clampColumns(next);
      setColumnsLocal(value);
      // Optimistic: the UI updates now; the PUT persists it for every page.
      // On failure the local choice stays put (the next settings load wins).
      void saveSettings({ ...settings, layoutColumns: value }).catch(() => {
        // Swallowed deliberately — see the note above.
      });
    },
    [settings, saveSettings],
  );

  const effective = isMobile ? MIN_COLUMNS : columns;
  const maxWidth = useMemo(() => maxWidthForColumns(effective), [effective]);
  const style = useMemo(() => ({ maxWidth: `${maxWidth}px` }), [maxWidth]);

  return { columns: effective, maxWidth, style, setColumns };
}

/**
 * Shared layout-column mapping — the single source of truth for the user's
 * "layout columns" preference (`user.settings.layoutColumns`, editable on the
 * Settings page and from the 1–4 select on the list pages).
 *
 * The preference drives four things app-wide: how many columns a list/feed
 * renders (via `MasonryGrid`), the max content width a page gets
 * (`maxWidthForColumns`), the field grid an edit form opens
 * (`fieldGridColumns`), and whether a detail page splits its main content and
 * side panel (`detailSplitColumns`). Keep it pure — no React (see the `utils/`
 * layer rule).
 */

/** Minimum selectable column count. */
export const MIN_COLUMNS = 1;
/** Maximum selectable column count. */
export const MAX_COLUMNS = 4;

/** The selectable column counts, in display order (1 → 4). */
export const COLUMN_OPTIONS = [1, 2, 3, 4] as const;

/**
 * Clamp an arbitrary value to the selectable column range (defensive against
 * stored settings written by an older/newer build or a stray keyboard entry).
 */
export function clampColumns(columns: number): number {
  const n = Math.round(columns);
  if (!Number.isFinite(n)) {
    return MIN_COLUMNS;
  }
  return Math.min(Math.max(n, MIN_COLUMNS), MAX_COLUMNS);
}

/**
 * The shared max content width (px) for a page at the given column count:
 * 1 → 800px (a single reading column), 2 → 1200px, 3 → 1680px, 4 → 2160px.
 *
 * Every list/content page uses this mapping so the chosen preference reads as
 * the same width everywhere, no matter which page set it (this replaces the
 * per-page hardcoded `max-width` values that used to disagree).
 */
export function maxWidthForColumns(columns: number): number {
  const n = clampColumns(columns);
  const widths = [800, 1200, 1680, 2160] as const;
  return widths[n - 1];
}

/**
 * A CSS `grid-template-columns` value for a field grid at the given column
 * count, capped so it never opens more tracks than there are fields
 * (`maxCols`). At 1 column (or any value that clamps to 1) it collapses to a
 * single track — so edit pages read as one stacked column on mobile / in
 * single-column mode and split into an N-column grid at 2+.
 *
 * `minmax(0, 1fr)` lets tracks shrink below their content's min-width, so long
 * values (e.g. a subject name) can't blow the grid out past the page edge.
 */
export function fieldGridColumns(columns: number, maxCols: number): string {
  const n = clampColumns(columns);
  if (n <= 1 || maxCols < 2) {
    return '1fr';
  }
  return `repeat(${Math.min(n, maxCols)}, minmax(0, 1fr))`;
}

/**
 * A CSS `grid-template-columns` value for the detail-page split: at 1 column
 * the main content and its side panel stack in a single track; at 2+ they sit
 * side by side — a fluid main column plus a 360px panel. The split is binary
 * (main + one secondary), so it does not gain more tracks as the count rises
 * past 2 — the page width already grows via `maxWidthForColumns`.
 */
export function detailSplitColumns(columns: number): string {
  return clampColumns(columns) <= 1 ? '1fr' : 'minmax(0, 1fr) minmax(0, 360px)';
}

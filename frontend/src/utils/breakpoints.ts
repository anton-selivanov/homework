/**
 * Single source of truth for the viewport breakpoints used in JS.
 *
 * `MOBILE_MAX_WIDTH_PX` is the one number that defines "mobile". The JS
 * `matchMedia` queries below are **derived from it**, so the boundary lives in
 * exactly one place in code.
 *
 * The CSS side can't read JS, so the same boundary is declared as
 * `--breakpoint-mobile` in `styles/tokens.css` and appears in the `@media`
 * rules across the component styles. `breakpoints.test.ts` asserts the CSS
 * mobile boundaries still match this constant — change one, run the test, and
 * it names every file you still need to update.
 */

/** The mobile boundary in CSS px. Viewports ≤ this width use the mobile shell. */
export const MOBILE_MAX_WIDTH_PX = 768;

/**
 * Matches on the mobile shell: phones / portrait tablets by width, **plus**
 * landscape *phones* — their long edge (≈812–932 CSS px) is wider than the
 * mobile boundary, so the width test alone would misclassify them as desktop
 * and flip the app to the cramped fixed-sidebar layout. A phone in landscape
 * is short (≤ ~600px) and wide-but-not-a-tablet, so we match it explicitly;
 * landscape tablets / desktops are excluded by the height + width caps.
 */
export const MOBILE_QUERY =
  `(max-width: ${MOBILE_MAX_WIDTH_PX}px), ` +
  `(orientation: landscape) and (max-height: 600px) and (max-width: 1024px)`;

/**
 * The complement of the mobile boundary: `true` when the viewport is wide
 * enough for the full 7-day weekly grid (below it, `Schedule` falls back to
 * the single-day view).
 */
export const SCHEDULE_GRID_QUERY = `(min-width: ${MOBILE_MAX_WIDTH_PX + 1}px)`;

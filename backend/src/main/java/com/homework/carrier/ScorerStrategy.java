package com.homework.carrier;

/**
 * How a question's matched items — the selected options (CHOICE) or the keywords found in
 * a free-text answer (TEXT) — combine into a single 0.0–1.0 score for one question.
 *
 * <p>
 * Every item always carries an individual 0.0–1.0 weight (its "partial credit" value);
 * the strategy decides how those combine once the matched items are known:
 * <ul>
 * <li>{@link #PARTIAL_CREDIT} — sum the matched items' scores, capped at 1.0.</li>
 * <li>{@link #BEST_PICK} — the highest single matched score wins.</li>
 * <li>{@link #ALL_OR_NOTHING} — full marks (1.0) only if the matched set is exactly the
 * set of fully-correct (1.0) items; otherwise 0.0.</li>
 * </ul>
 *
 * <p>
 * Stored per question as a {@code VARCHAR} column ({@code scorer_strategy}).
 */
public enum ScorerStrategy {

	PARTIAL_CREDIT, BEST_PICK, ALL_OR_NOTHING;

}

package com.homework.dto.quiz;

import jakarta.validation.constraints.NotBlank;

/**
 * One stored pair on a MATCH or SORT question: the {@code left} item and its correct
 * {@code right} partner. For MATCH it is a one-to-one connection (no item repeats on
 * either side); for SORT the {@code left} is a card, the {@code right} the area it
 * belongs to, and several cards may share the same area (duplicate {@code right} values
 * are the normal shape of a SORT key). The question's answer key is the full list of
 * these pairs (≥2), persisted as a JSON array of {@code {left, right}} objects in the
 * {@code options} column; the student's answer is the list of pairs they made.
 *
 * <p>
 * Each correct pair earns 1/N of the question under {@code PARTIAL_CREDIT}, or the whole
 * set is required under {@code ALL_OR_NOTHING} (see {@code MatchScorer} /
 * {@code SortScorer}).
 */
public record MatchPair(@NotBlank(message = "The left item of a match pair is required") String left,
		@NotBlank(message = "The right item of a match pair is required") String right) {
}

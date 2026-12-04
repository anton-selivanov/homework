package com.homework.carrier;

/**
 * The kind of answer a {@link QuizQuestion} expects, which selects the scoring rule
 * applied to it (see {@code ScoringService}):
 * <ul>
 * <li>{@code TEXT} — free-form text; scored against the question's keywords.</li>
 * <li>{@code CHOICE} — multiple choice (multi-select); scored against the selected
 * options.</li>
 * <li>{@code ORDER} — put the items in the correct order; the student submits the items
 * in their chosen sequence, scored against the stored sequence (positions + transitions,
 * or all-or-nothing).</li>
 * <li>{@code MATCH} — connect each item of one set to its partner in another set; the
 * answer key is the stored match pairs, the student submits the pairs they made, and each
 * correct pair earns 1/N of the question (or all-or-nothing).</li>
 * <li>{@code SORT} — place each card into its correct area (one area can hold several
 * cards); the answer key is the stored card→area pairs, the student submits the
 * placements they made, and each correct card earns 1/N of the question (or
 * all-or-nothing).</li>
 * </ul>
 *
 * <p>
 * All kinds carry their answer key as scored items ({@code options}) plus a
 * {@link ScorerStrategy} that combines the matched items into a 0.0–1.0 score. For ORDER
 * the ARRAY ORDER of the options IS the answer key (the correct sequence); item weights
 * are ignored. Stored in the database as the enum name (VARCHAR). Adding a new type is a
 * one-line change: add a constant here and register a {@code QuestionScorer}.
 */
public enum QuizQuestionType {

	TEXT, CHOICE, ORDER, MATCH, SORT

}

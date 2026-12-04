package com.homework.dto.quiz;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;

import java.math.BigDecimal;

/**
 * One scored item on a quiz question.
 *
 * <p>
 * This is the unified answer-key element: for a CHOICE question the {@code text} is the
 * option label the student selects; for a TEXT question it is a keyword that must appear
 * in the student's free-text answer; for an ORDER question it is one item of the correct
 * sequence (where the ARRAY ORDER is the answer key and {@code score} is ignored).
 * Otherwise {@code score} is the item's 0.0–1.0 weight (its "partial credit" value).
 *
 * <p>
 * {@code QuizQuestion.options} is persisted as a JSON array of these, and the question's
 * {@code scorer_strategy} decides how the matched items' scores combine into a single
 * 0.0–1.0 question score.
 */
public record QuestionOption(@NotBlank String text,
		@DecimalMin(value = "0.0", message = "score must be between 0.0 and 1.0") @DecimalMax(value = "1.0",
				message = "score must be between 0.0 and 1.0") BigDecimal score) {
}

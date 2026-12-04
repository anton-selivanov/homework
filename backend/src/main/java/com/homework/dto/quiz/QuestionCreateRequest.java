package com.homework.dto.quiz;

import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Request to add a question to a pool.
 *
 * <p>
 * The answer key depends on the type: {@code options} carries the scored items — the
 * answer choices for CHOICE (≥2), the scored keywords for TEXT (≥1), or the items in
 * their CORRECT ORDER for ORDER (≥2 — the array order is the answer key and the weights
 * are ignored) — while {@code matchPairs} carries the correct pairs for MATCH (≥2, one to
 * one; the pairing itself is the key) and SORT (≥2, each left card into a right area,
 * where several cards may share one area). Which one applies is enforced per type by the
 * service validation. The {@code BEST_PICK} strategy is not allowed for ORDER, MATCH, or
 * SORT. {@code scorerStrategy} decides how the matched items' scores combine; it defaults
 * to {@code PARTIAL_CREDIT} when omitted.
 */
public record QuestionCreateRequest(
		@NotBlank(message = "Prompt is required") @Size(max = 5000,
				message = "Prompt must not exceed 5000 characters") String prompt,

		@NotNull(message = "Question type is required") QuizQuestionType type,

		@Valid List<QuestionOption> options,

		@Valid List<MatchPair> matchPairs,

		ScorerStrategy scorerStrategy) {
}

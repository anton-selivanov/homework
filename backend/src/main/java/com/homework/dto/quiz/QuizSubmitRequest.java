package com.homework.dto.quiz;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * A quiz submission: one answer per question presented. Answers are scored server-side
 * against each question's stored rule (see {@code ScoringService}).
 */
public record QuizSubmitRequest(@NotEmpty(message = "At least one answer is required") @Valid List<Answer> answers) {
	/**
	 * A single answer; {@code answer} is the free text (TEXT) or chosen option (CHOICE).
	 */
	public record Answer(@NotNull(message = "questionId is required") UUID questionId,

			String answer) {
	}
}

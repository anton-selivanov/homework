package com.homework.dto.quiz;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Points a QUIZ errand at a quiz (question bank), or re-points it to another.
 * {@code shuffle} is a display hint carried by the errand.
 */
public record QuizLinkRequest(@NotNull(message = "Quiz ID is required") UUID quizId,

		Boolean shuffle) {
}

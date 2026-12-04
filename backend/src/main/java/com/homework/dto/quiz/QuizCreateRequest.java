package com.homework.dto.quiz;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request to create a quiz (a reusable question bank).
 *
 * <p>
 * A subject is required: quizzes are scoped by subject for counters, filtering, search
 * and parent/kid access control.
 */
public record QuizCreateRequest(
		@NotBlank(message = "Quiz title is required") @Size(max = 255,
				message = "Quiz title must not exceed 255 characters") String title,

		@NotNull(message = "Subject ID is required") UUID subjectId) {
}

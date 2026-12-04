package com.homework.dto.quiz;

import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Partial update for a quiz: omitted fields are left unchanged. */
public record QuizUpdateRequest(@Size(max = 255, message = "Quiz title must not exceed 255 characters") String title,

		UUID subjectId) {
}

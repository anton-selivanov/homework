package com.homework.dto.errand;

import com.homework.carrier.ErrandKind;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * Partial update for an errand: any omitted (null) field is left unchanged, and a blank
 * string for a required field (title) is ignored so it can never be blanked (see
 * {@code PartialUpdate}).
 */
public record ErrandUpdateRequest(
		@Size(max = 255, message = "Errand title must not exceed 255 characters") String title,

		@Size(max = 5000, message = "Description must not exceed 5000 characters") String description,

		/** Optional: change the kind (SIMPLE/QUIZ/HABIT); null = unchanged. */
		ErrandKind kind,

		Long assigneeId,

		Long ownerId,

		UUID subjectId,

		Instant dueAt,

		Boolean isRecurring,

		@Size(max = 255, message = "Recurrence rule must not exceed 255 characters") String recurrenceRule) {
}

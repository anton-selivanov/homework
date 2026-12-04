package com.homework.dto.errand;

import com.homework.carrier.ErrandKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * Request to create an errand.
 *
 * <p>
 * The owner and creator default to the authenticated user; {@code assigneeId} (optional)
 * is who does the work. Kind-specific setup (SIMPLE tasks, a QUIZ pool, or a HABIT) is
 * configured through the dedicated sub-endpoints after creation — this only carries the
 * shared core fields.
 */
public record ErrandCreateRequest(
		@NotBlank(message = "Errand title is required") @Size(max = 255,
				message = "Errand title must not exceed 255 characters") String title,

		@Size(max = 5000, message = "Description must not exceed 5000 characters") String description,

		@NotNull(message = "Errand kind is required") ErrandKind kind,

		Long assigneeId,

		@NotNull(message = "Subject ID is required") UUID subjectId,

		Instant dueAt,

		Boolean isRecurring,

		@Size(max = 255, message = "Recurrence rule must not exceed 255 characters") String recurrenceRule) {
}

package com.homework.dto.occasion;

import java.time.Instant;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request DTO for creating a new occasion.
 */
public record OccasionCreateRequest(
		@NotBlank(message = "Occasion title is required") @Size(max = 255,
				message = "Title must not exceed 255 characters") String title,

		String description,

		@NotNull(message = "Start time is required") Instant startAt,

		@NotNull(message = "End time is required") Instant endAt,

		@NotBlank(message = "Color is required") @Size(max = 20,
				message = "Color code must not exceed 20 characters") String color,

		String location,

		@NotNull(message = "Subject ID is required") UUID subjectId) {
}

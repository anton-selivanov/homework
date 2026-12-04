package com.homework.dto.occasion;

import java.time.Instant;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request DTO for updating an existing occasion. Fields are optional to allow partial
 * updates: a non-null field overwrites the current value, a null field is left unchanged.
 * A blank (whitespace) {@code title} is ignored and treated as "no change" (a title is
 * required).
 */
public record OccasionUpdateRequest(@Size(max = 255, message = "Title must not exceed 255 characters") String title,

		String description,

		Instant startAt,

		Instant endAt,

		@Size(max = 20, message = "Color code must not exceed 20 characters") String color,

		String location,

		UUID subjectId) {
}

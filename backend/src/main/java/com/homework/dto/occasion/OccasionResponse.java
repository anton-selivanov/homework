package com.homework.dto.occasion;

import java.time.Instant;
import java.util.UUID;

/**
 * Response DTO for occasions.
 */
public record OccasionResponse(UUID id, String title, String description, Instant startAt, Instant endAt, String color,
		String location, UUID subjectId) {

	/**
	 * Returns a copy of this response with a different effective display {@code color}.
	 */
	public OccasionResponse withColor(String color) {
		return new OccasionResponse(id, title, description, startAt, endAt, color, location, subjectId);
	}
}

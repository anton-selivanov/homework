package com.homework.dto.subject;

import jakarta.validation.constraints.Size;

/**
 * Request DTO for updating an existing subject. Fields are optional to allow partial
 * updates: a non-null field overwrites the current value, a null field is left unchanged.
 * A blank (empty or whitespace) {@code name} or {@code color} is ignored and treated as
 * "no change".
 */
public record SubjectUpdateRequest(
		@Size(max = 100, message = "Subject name must not exceed 100 characters") String name,

		String description,

		@Size(max = 20, message = "Color code must not exceed 20 characters") String color,

		Integer orderNumber,

		/**
		 * Parent-subject flag; a {@code null} value leaves the current flag unchanged.
		 */
		Boolean parent) {
}

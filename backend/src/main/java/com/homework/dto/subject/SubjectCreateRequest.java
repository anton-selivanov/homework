package com.homework.dto.subject;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotNull;

/**
 * Request DTO for creating a new subject.
 */
public record SubjectCreateRequest(
		@NotBlank(message = "Subject name is required") @Size(max = 100,
				message = "Subject name must not exceed 100 characters") String name,

		String description,

		@NotBlank(message = "Color is required") @Size(max = 20,
				message = "Color code must not exceed 20 characters") String color,

		Integer orderNumber,

		/**
		 * Mark as a parent subject (hidden from kids). {@code null} means {@code false}.
		 */
		Boolean parent) {
}

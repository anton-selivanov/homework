package com.homework.dto.errand;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request to add a task to a SIMPLE errand's checklist. {@code weight} (>= 1) is the
 * task's share of the errand's progress and defaults to 1 when omitted.
 */
public record TaskRequest(
		@NotBlank(message = "Task text is required") @Size(max = 2000,
				message = "Task text must not exceed 2000 characters") String text,
		@Min(value = 1, message = "Task weight must be at least 1") Integer weight) {
}

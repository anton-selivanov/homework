package com.homework.dto.errand;

import jakarta.validation.constraints.Min;

/**
 * A partial update to a SIMPLE errand's task: the done flag and/or the weight (>= 1). The
 * service requires at least one field to be present. A task's linked proof post is set
 * and removed via the dedicated {@code .../proof} endpoints — a nullable id can't be
 * expressed as "absent" in a partial update.
 */
public record TaskToggleRequest(Boolean done,
		@Min(value = 1, message = "Task weight must be at least 1") Integer weight) {
}

package com.homework.dto.error;

import java.time.Instant;

/**
 * Standardized error response for the API.
 */
public record ErrorResponse(Instant timestamp, int status, String errorCode, String message) {
	public ErrorResponse(int status, String errorCode, String message) {
		this(Instant.now(), status, errorCode, message);
	}

	public ErrorResponse(int status, String message) {
		this(Instant.now(), status, "GENERAL_ERROR", message);
	}
}

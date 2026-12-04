package com.homework.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for user login.
 */
public record LoginRequest(
		@NotBlank(message = "Username is required") @Size(max = 32,
				message = "Username must be at most 32 characters") String username,

		@NotBlank(message = "Password is required") @Size(max = 100,
				message = "Password must be at most 100 characters") String password) {
}

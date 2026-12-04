package com.homework.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for an admin-initiated password reset.
 */
public record AdminResetPasswordRequest(
		@NotBlank(message = "Username is required") @Size(max = 32,
				message = "Username must be at most 32 characters") String username,

		@NotBlank(message = "New password is required") @Size(min = 3, max = 100,
				message = "Password must be 3 to 100 characters") String newPassword) {
}

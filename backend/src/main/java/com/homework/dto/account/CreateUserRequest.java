package com.homework.dto.account;

import com.homework.carrier.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request to create a new account (admin only).
 *
 * <p>
 * {@code role}, {@code active} and {@code parent} are optional on the wire and default in
 * the service to READER / true / false when absent — a new account starts as an active,
 * read-only, non-parent user until the admin says otherwise.
 */
public record CreateUserRequest(
		@NotBlank(message = "Username is required") @Size(max = 32,
				message = "Username must be at most 32 characters") String username,

		/** Optional friendly display name shown to readers in place of the username. */
		@Size(max = 32, message = "Nickname must be at most 32 characters") String nickname,

		@NotBlank(message = "Email is required") @Size(max = 100,
				message = "Email must be at most 100 characters") String email,

		@NotBlank(message = "Password is required") @Size(min = 3, max = 100,
				message = "Password must be 3 to 100 characters") String password,

		Role role, Boolean active, Boolean parent) {
}

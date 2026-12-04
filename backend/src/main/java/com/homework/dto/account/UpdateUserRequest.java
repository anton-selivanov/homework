package com.homework.dto.account;

import com.homework.carrier.Role;
import jakarta.validation.constraints.Size;

/**
 * Request to update an existing account (admin only). A partial update: any field that is
 * {@code null} (absent) leaves the stored value unchanged.
 *
 * <p>
 * {@code username} is deliberately absent — it is the unique key behind JWTs and the
 * author/owner/assignee references, so it is immutable after creation. {@code password},
 * when present and non-blank, resets the account's password; a blank/absent password
 * leaves it unchanged. {@code nickname}, when present, replaces the stored value (a blank
 * value clears it).
 */
public record UpdateUserRequest(@Size(max = 100, message = "Email must be at most 100 characters") String email,
		@Size(max = 32, message = "Nickname must be at most 32 characters") String nickname, Role role, Boolean active,
		Boolean parent, @Size(min = 3, max = 100, message = "Password must be 3 to 100 characters") String password) {
}

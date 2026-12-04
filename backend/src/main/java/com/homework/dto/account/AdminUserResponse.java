package com.homework.dto.account;

import com.homework.carrier.Role;

/**
 * A full account record for admin user management (list / create / update). Carries the
 * identity (username/email) and the account state (role/active/parent) an admin may set —
 * never the password.
 */
public record AdminUserResponse(Long id, String username, String nickname, String email, Role role, boolean active,
		boolean parent) {
}

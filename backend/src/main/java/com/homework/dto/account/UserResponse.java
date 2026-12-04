package com.homework.dto.account;

import com.homework.carrier.Role;

/**
 * A lightweight user reference, used to populate owner/assignee pickers.
 *
 * <p>
 * {@code username} is the account's real (unique) name; {@code nickname} is the optional
 * friendly alias a viewer may prefer to see (staff switch between them in their settings
 * — the frontend renders the label, so both values are exposed here).
 */
public record UserResponse(Long id, String username, String nickname, Role role) {
}

package com.homework.dto.account;

/**
 * Response DTO for the current user's personal settings.
 *
 * @param parent whether the current user has the parent account flag.
 * @param nickname the current user's own nickname (shown in place of their username), or
 * {@code null} when none is set.
 * @param settings the stored settings, or {@code null} when none were saved yet.
 */
public record SettingsResponse(boolean parent, String nickname, UserSettings settings) {
}

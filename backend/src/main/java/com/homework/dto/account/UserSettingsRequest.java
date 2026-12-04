package com.homework.dto.account;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for saving the current user's personal settings (full replacement of the
 * stored settings object).
 */
public record UserSettingsRequest(UUID defaultSubjectId,

		/**
		 * Legacy ('single' | 'two'); optional — accepted for old clients, never stored.
		 */
		@Pattern(regexp = "single|two", message = "Layout mode must be 'single' or 'two'") String layoutMode,
		/** Number of layout columns (1–4) shared across the app's list/content pages. */
		@NotNull(message = "Layout columns is required") @Min(1) @Max(4) Integer layoutColumns,
		/** Optional: whether the posts feed shows the viewer's errand auto-reports. */
		Boolean showErrandReports,
		/**
		 * Optional: items per page on paged lists (1–100); null = the app default (10).
		 * Editors only — for readers the service stores the app default (10) whatever is
		 * sent.
		 */
		@Min(1) @Max(100) Integer pageSize,
		/**
		 * Optional: the single "Enable favourites" switch (posts, occasions, errands).
		 */
		Boolean favouritePostsEnabled,
		/** Optional: the consolidated starred list (all kinds), in the order added. */
		List<UUID> favouriteIds,
		/**
		 * Optional: how a staff member wants others' names shown — {@code "DEFAULT"} (the
		 * app default, i.e. username), {@code "USERNAMES"} or {@code "NICKNAMES"}.
		 * Ignored for readers (who always see the nickname).
		 */
		@Pattern(regexp = "DEFAULT|USERNAMES|NICKNAMES",
				message = "Name display must be 'DEFAULT', 'USERNAMES' or 'NICKNAMES'") String nameDisplay,
		/**
		 * Optional: the user's own nickname — the name readers see in place of their
		 * username. Stored on the account (not the settings blob); blank clears it.
		 */
		@Size(max = 32, message = "Nickname must be at most 32 characters") String nickname) {
}

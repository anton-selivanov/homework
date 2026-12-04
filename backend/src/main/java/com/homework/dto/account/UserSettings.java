package com.homework.dto.account;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.UUID;

/**
 * The user's personal UI settings as persisted in the {@code user.settings} JSON column.
 *
 * @param defaultSubjectId the default subject filter on the posts page; {@code null}
 * means "all subjects".
 * @param layoutMode deprecated layout preference ({@code "single"} or {@code "two"}),
 * kept only so settings blobs saved before {@code layoutColumns} still parse; new saves
 * leave this {@code null}.
 * @param layoutColumns the number of layout columns (1–4) shared across the app's list
 * and content pages; {@code null} on blobs saved before this field (the frontend falls
 * back to its built-in default).
 * @param showErrandReports whether the posts feed shows the viewer's errand auto-reports
 * by default; {@code null} (not yet saved) means the built-in default ({@code false}).
 * @param pageSize the number of items per page on paged lists (1–100) — an editors-only
 * setting: for READER accounts {@code SettingsService} stores the app default (10)
 * whatever is sent. {@code null} on blobs saved before this field (the frontend falls
 * back to its built-in default, 10).
 * @param favouritePostsEnabled the single "Enable favourites" switch (the favourites nav
 * item + the star on posts, occasions and errands); {@code null} (not yet saved) means
 * the built-in default ({@code false}).
 * @param favouriteIds the ids of everything the user has starred (posts, occasions and
 * errands together), in the order added; the single source of truth for favourites.
 * @param nameDisplay how a staff member wants others' names shown — {@code "NICKNAMES"},
 * {@code "USERNAMES"} or {@code "DEFAULT"} (the app default: username). Ignored for
 * readers, who always see the nickname (falling back to the username); {@code null} (not
 * yet saved) means the built-in default ({@code "DEFAULT"}).
 * @param activeSeederId the id of the seeder currently being edited by an admin (the
 * single "active editable seeder"); {@code null} (not yet set) means none. An ADMIN-only
 * surface: it is written by the seed-active endpoint and read back by it; the
 * personal-settings save preserves whatever is already stored so it is never clobbered.
 *
 * <p>
 * {@code @JsonIgnoreProperties(ignoreUnknown = true)} keeps settings blobs saved with
 * fields this record no longer declares parseable as it evolves — unknown keys are simply
 * ignored.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record UserSettings(UUID defaultSubjectId, String layoutMode, Integer layoutColumns, Boolean showErrandReports,
		Integer pageSize, Boolean favouritePostsEnabled, List<UUID> favouriteIds, String nameDisplay,
		String activeSeederId) {
}

package com.homework.service.account;

import com.homework.dto.account.UserSettings;
import com.homework.carrier.User;
import org.springframework.stereotype.Component;

/**
 * Resolves how a user's name is displayed to the current viewer — the single source of
 * truth for every name surface (post author, comments, errand owner/assignee).
 *
 * <p>
 * The rule: a <em>reader</em> always sees the user's nickname (falling back to the
 * username when none is set); a <em>staff</em> member sees their personal preference —
 * {@code "NICKNAMES"} shows the nickname (falling back to the username), while
 * {@code "USERNAMES"} / {@code "DEFAULT"} (the app default) show the username. The
 * preference lives in the viewer's {@code user.settings} JSON blob, read through the
 * shared {@link UserSettingsReader}.
 */
@Component
public class NameResolver {

	private static final String NICKNAMES = "NICKNAMES";

	private final UserSettingsReader settingsReader;

	public NameResolver(UserSettingsReader settingsReader) {
		this.settingsReader = settingsReader;
	}

	/**
	 * The name of {@code target} as the {@code viewer} should see it.
	 * @param target the user whose name is shown; {@code null} returns {@code null}.
	 * @param viewer the current viewer; {@code null} (or a reader) is treated as a
	 * reader.
	 * @return the nickname or username to display, or {@code null} when {@code target} is
	 * {@code null}.
	 */
	public String displayName(User target, User viewer) {
		if (target == null) {
			return null;
		}
		if (viewer == null || viewer.getRole() == null || !viewer.getRole().isStaff()) {
			return nicknameOrUsername(target);
		}
		return NICKNAMES.equals(nameDisplayOf(viewer)) ? nicknameOrUsername(target) : target.getUsername();
	}

	/**
	 * The user's nickname, falling back to the username when the nickname is
	 * absent/blank.
	 * @param user the target user (must be non-null).
	 * @return a non-blank display name.
	 */
	public String nicknameOrUsername(User user) {
		String nickname = user.getNickname();
		if (nickname != null && !nickname.isBlank()) {
			return nickname.trim();
		}
		return user.getUsername();
	}

	/**
	 * Reads the viewer's stored {@code nameDisplay} preference ({@code null} when
	 * unset/unreadable).
	 */
	private String nameDisplayOf(User viewer) {
		UserSettings settings = settingsReader.read(viewer);
		return settings == null ? null : settings.nameDisplay();
	}

}

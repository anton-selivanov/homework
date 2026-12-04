package com.homework.service.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.UserSettings;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.util.Json;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies the viewer-aware name-display rule: readers always see the nickname (falling
 * back to the username), staff see their own {@code nameDisplay} preference, and edge
 * cases (null target/viewer, corrupt settings) resolve safely.
 */
class NameResolverTest {

	private final ObjectMapper objectMapper = new ObjectMapper();

	private final NameResolver resolver = new NameResolver(new UserSettingsReader(objectMapper));

	private User user(long id, String username, String nickname, Role role) {
		User u = new User();
		u.setId(id);
		u.setUsername(username);
		u.setNickname(nickname);
		u.setRole(role);
		return u;
	}

	private User staffViewer(String nameDisplay) {
		User v = user(1L, "viewer", null, Role.EDITOR);
		v.setSettings(Json.serialize(objectMapper,
				new UserSettings(null, null, 2, null, null, null, List.of(), nameDisplay, null)));
		return v;
	}

	@Test
	void readerAlwaysSeesNickname() {
		User target = user(2L, "Carol", "Car", Role.EDITOR);
		assertEquals("Car", resolver.displayName(target, user(1L, "reader", null, Role.READER)));
	}

	@Test
	void readerFallsBackToUsernameWhenNoNickname() {
		User target = user(2L, "Carol", null, Role.EDITOR);
		assertEquals("Carol", resolver.displayName(target, user(1L, "reader", null, Role.READER)));
	}

	@Test
	void staffDefaultSeesUsername() {
		User target = user(2L, "Carol", "Car", Role.EDITOR);
		assertEquals("Carol", resolver.displayName(target, staffViewer("DEFAULT")));
	}

	@Test
	void staffNicknamesModeSeesNickname() {
		User target = user(2L, "Carol", "Car", Role.EDITOR);
		assertEquals("Car", resolver.displayName(target, staffViewer("NICKNAMES")));
	}

	@Test
	void staffUsernamesModeSeesUsername() {
		User target = user(2L, "Carol", "Car", Role.EDITOR);
		assertEquals("Carol", resolver.displayName(target, staffViewer("USERNAMES")));
	}

	@Test
	void staffUnsetSettingDefaultsToUsername() {
		User target = user(2L, "Carol", "Car", Role.EDITOR);
		assertEquals("Carol", resolver.displayName(target, user(1L, "viewer", null, Role.EDITOR)));
	}

	@Test
	void nullViewerIsTreatedAsReader() {
		User target = user(2L, "Carol", "Car", Role.EDITOR);
		assertEquals("Car", resolver.displayName(target, null));
	}

	@Test
	void nullTargetReturnsNull() {
		assertNull(resolver.displayName(null, user(1L, "reader", null, Role.READER)));
	}

	@Test
	void corruptSettingsBlobFallsBackToUsernameForStaff() {
		User target = user(2L, "Carol", "Car", Role.EDITOR);
		User staff = user(1L, "viewer", null, Role.EDITOR);
		staff.setSettings("this is not valid json");
		assertEquals("Carol", resolver.displayName(target, staff));
	}

}

package com.homework.service.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.UserSettings;
import com.homework.carrier.User;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The shared settings-blob reader: a saved blob parses to the typed record, and an absent
 * or corrupt blob degrades to "no settings" (null) rather than breaking the read.
 */
class UserSettingsReaderTest {

	private final UserSettingsReader reader = new UserSettingsReader(new ObjectMapper());

	@Test
	void savedBlobParsesToTypedSettings() {
		User user = new User();
		user.setSettings(
				"{\"defaultSubjectId\":\"33333333-3333-3333-3333-333333333333\",\"layoutColumns\":2,\"favouriteIds\":[\"55555555-5555-5555-5555-555555555555\",\"66666666-6666-6666-6666-666666666666\"]}");

		UserSettings settings = reader.read(user);

		assertEquals(UUID.fromString("33333333-3333-3333-3333-333333333333"), settings.defaultSubjectId());
		assertEquals(2, settings.layoutColumns());
		assertEquals(List.of(UUID.fromString("55555555-5555-5555-5555-555555555555"),
				UUID.fromString("66666666-6666-6666-6666-666666666666")), settings.favouriteIds());
	}

	@Test
	void absentOrBlankBlobYieldsNull() {
		User user = new User();
		assertNull(reader.read(user));
		user.setSettings("   ");
		assertNull(reader.read(user));
		assertNull(reader.read((User) null));
	}

	@Test
	void corruptBlobDegradesToNull() {
		User user = new User();
		user.setSettings("this is not valid json");

		assertNull(reader.read(user));
	}

	@Test
	void settingsWithoutStarredListKeepsNullFavouriteIds() {
		UserSettings settings = reader.read("{\"defaultSubjectId\":\"33333333-3333-3333-3333-333333333333\"}");

		assertTrue(settings != null && settings.favouriteIds() == null);
	}

}

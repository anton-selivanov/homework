package com.homework.service.account;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.UserSettings;
import com.homework.carrier.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The single typed reader for the {@code user.settings} JSON blob. Every read side — the
 * settings API ({@code SettingsService}), the favourites list ({@code FavouriteService})
 * and the name-display preference ({@code NameResolver}) — goes through here, so the
 * blob's shape has exactly one typed definition per direction: written by
 * {@code SettingsService} (the same {@link UserSettings} record) and read here.
 *
 * <p>
 * A {@code null}/blank blob means "no settings saved yet" (→ {@code null}); a corrupt
 * blob degrades to the same (logged) rather than breaking whatever read hit it — the
 * frontend then falls back to its built-in defaults.
 */
@Component
public class UserSettingsReader {

	private static final Logger log = LoggerFactory.getLogger(UserSettingsReader.class);

	private static final TypeReference<UserSettings> SETTINGS_TYPE = new TypeReference<>() {
	};

	private final ObjectMapper objectMapper;

	public UserSettingsReader(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	/**
	 * The user's stored settings, or {@code null} when none are saved or the stored value
	 * is unreadable.
	 */
	public UserSettings read(User user) {
		if (user == null) {
			return null;
		}
		return read(user.getSettings());
	}

	/**
	 * Parses a raw {@code user.settings} JSON blob (null/blank → {@code null}).
	 */
	public UserSettings read(String settingsJson) {
		if (settingsJson == null || settingsJson.isBlank()) {
			return null;
		}
		try {
			return objectMapper.readValue(settingsJson, SETTINGS_TYPE);
		}
		catch (JsonProcessingException ex) {
			log.warn("Stored user settings blob is unreadable; treating as unset: {}", ex.getMessage());
			return null;
		}
	}

}

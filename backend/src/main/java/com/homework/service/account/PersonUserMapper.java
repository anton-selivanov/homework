package com.homework.service.account;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Person;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Maps between the {@code person} table (the 5-table model's actor table, the single
 * account source, see {@code docs/DATA_MODEL.md} §4.1) and the in-memory {@code User}
 * shape the service layer consumes as its account carrier.
 *
 * <p>
 * Section mapping (one direction per method, shapes kept in lockstep with the write side
 * — {@link PersonWrites}):
 *
 * <ul>
 * <li>{@code name} — {@code {login, nick?}} ⇄ {@code username} / {@code nickname}</li>
 * <li>{@code password} — {@code {algorithm, hash, ...}} ⇄ {@code password} (the bcrypt
 * hash)</li>
 * <li>{@code permissions} — {@code {role, active, parent}} ⇄ {@code role} /
 * {@code active} / {@code parent}</li>
 * <li>{@code contacts} — {@code {email?}} ⇄ {@code email}</li>
 * <li>{@code settings} — the settings JSON blob, verbatim both ways</li>
 * </ul>
 *
 * <p>
 * Tolerant on read: a missing {@code active} means active, an unknown/missing role
 * degrades to {@code READER} (least privilege), a missing {@code parent} means
 * non-parent. A row without {@code name.login} cannot authenticate — the caller must
 * treat that as unauthenticatable.
 */
@Component
public class PersonUserMapper {

	private static final Logger log = LoggerFactory.getLogger(PersonUserMapper.class);

	private final ObjectMapper objectMapper;

	public PersonUserMapper(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	/**
	 * The in-memory account shape for a person row.
	 * @return the materialized {@code User}, or {@code null} when the row's
	 * {@code name.login} is missing (such a row cannot authenticate and must not).
	 */
	public User toUser(Person person) {
		if (person == null) {
			return null;
		}
		JsonNode name = tree(person.getName(), "name");
		if (name == null) {
			return null;
		}
		String login = text(name, "login");
		if (login == null || login.isBlank()) {
			log.warn("Person id={} has no name.login; cannot materialize an identity", person.getId());
			return null;
		}
		User user = new User();
		user.setId(person.getId());
		user.setUsername(login);
		user.setNickname(text(name, "nick"));

		JsonNode password = tree(person.getPassword(), "password");
		if (password != null) {
			user.setPassword(text(password, "hash"));
		}

		JsonNode permissions = tree(person.getPermissions(), "permissions");
		if (permissions != null) {
			user.setRole(roleOf(text(permissions, "role")));
			user.setActive(!permissions.hasNonNull("active") || permissions.get("active").asBoolean(true));
			user.setParent(permissions.hasNonNull("parent") && permissions.get("parent").asBoolean(false));
		}

		JsonNode contacts = tree(person.getContacts(), "contacts");
		if (contacts != null) {
			user.setEmail(text(contacts, "email"));
		}
		user.setSettings(person.getSettings());
		return user;
	}

	/** {@code {login, nick?}} — the name section. */
	public String nameJson(User user) {
		Map<String, Object> name = new LinkedHashMap<>();
		name.put("login", user.getUsername());
		if (user.getNickname() != null && !user.getNickname().isBlank()) {
			name.put("nick", user.getNickname());
		}
		return Json.serialize(objectMapper, name);
	}

	/** {@code {algorithm, hash}} — the credential section (bcrypt). */
	public String passwordJson(User user) {
		Map<String, Object> password = new LinkedHashMap<>();
		password.put("algorithm", "bcrypt");
		password.put("hash", user.getPassword() == null ? "" : user.getPassword());
		return Json.serialize(objectMapper, password);
	}

	/** {@code {role, active, parent}} — the access grant the enforcer reads. */
	public String permissionsJson(User user) {
		Map<String, Object> permissions = new LinkedHashMap<>();
		permissions.put("role", user.getRole() != null ? user.getRole().name().toLowerCase(Locale.ROOT) : "reader");
		permissions.put("active", Boolean.TRUE.equals(user.getActive()));
		permissions.put("parent", Boolean.TRUE.equals(user.getParent()));
		return Json.serialize(objectMapper, permissions);
	}

	/**
	 * {@code {email}} when the account has one; {@code null} (column stays null)
	 * otherwise.
	 */
	public String contactsJson(User user) {
		if (user.getEmail() == null || user.getEmail().isBlank()) {
			return null;
		}
		return Json.serialize(objectMapper, Map.of("email", user.getEmail()));
	}

	private JsonNode tree(String json, String section) {
		if (json == null || json.isBlank()) {
			return null;
		}
		try {
			return objectMapper.readTree(json);
		}
		catch (JsonProcessingException e) {
			log.warn("Stored person {} section is unreadable; treating as absent: {}", section, e.getMessage());
			return null;
		}
	}

	private static String text(JsonNode node, String field) {
		JsonNode value = node.get(field);
		return value == null || value.isNull() ? null : value.asText();
	}

	private static Role roleOf(String role) {
		if (role == null) {
			return null;
		}
		try {
			return Role.valueOf(role.trim().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException e) {
			return Role.READER;
		}
	}

}

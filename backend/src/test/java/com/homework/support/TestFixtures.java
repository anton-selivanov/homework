package com.homework.support;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Shared fixtures for the opt-in integration tests: the account row — one {@code person}
 * row (accounts are person-primary), inserted idempotently
 * ({@code ON CONFLICT DO NOTHING}) so a test may name the id in its rows.
 */
public final class TestFixtures {

	private TestFixtures() {
	}

	/**
	 * The account row at the next person id, returning that id.
	 */
	public static long person(JdbcTemplate jdbc, String login, String role) {
		Long id = jdbc.queryForObject("SELECT nextval(pg_get_serial_sequence('person', 'id'))", Long.class);
		return person(jdbc, id, login, role);
	}

	/**
	 * The account row at an explicit id (a fixture that names the id in its rows —
	 * {@code OVERRIDING SYSTEM VALUE}).
	 */
	public static long person(JdbcTemplate jdbc, long id, String login, String role) {
		jdbc.update(
				"INSERT INTO person (id, name, password, permissions, registered, updated) OVERRIDING SYSTEM VALUE"
						+ " VALUES (?, ?::jsonb, ?::jsonb, ?::jsonb, now(), now())" + " ON CONFLICT (id) DO NOTHING",
				id, "{\"login\":\"" + login + "\"}", "{\"algorithm\":\"bcrypt\",\"hash\":\"$2a$10$test-hash\"}",
				"{\"role\":\"" + role.toLowerCase() + "\",\"active\":true,\"parent\":false}");
		return id;
	}

}

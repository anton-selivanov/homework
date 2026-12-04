package com.homework;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.service.audit.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The audit trail's record write (refactor plan step 6.1, slice 8) end-to-end on real
 * Postgres: {@code AuditService.log} writes the append-only {@code record} row with the
 * exact shape the admin read consumes (the action as event, the person as the typed actor
 * edge, the shared note shape in details). A rolled-back business operation drops its
 * record.
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@link RecordReadApiTest}:
 *
 * <pre>
 * mvn test -Dtest=RecordAuditWriteIntegrationTest -Dbackend.integration=true
 * </pre>
 *
 * <p>
 * It uses a throwaway database (ddl-auto create-drop creates the 5-table model's rows;
 * the legacy {@code log} table no longer exists) and starts every test from an empty
 * record state.
 */
@SpringBootTest
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class RecordAuditWriteIntegrationTest {

	@Autowired
	private AuditService auditService;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private JdbcTemplate jdbc;

	private final ObjectMapper mapper = new ObjectMapper();

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "record_audit_write_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the audit write test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
		// No seeded content: the rows asserted below are the test's own only.
		registry.add("app.seed.enabled", () -> "false");
		// Isolate upload storage in a throwaway temp dir (see RecordReadApiTest).
		String uploadDir;
		try {
			uploadDir = java.nio.file.Files.createTempDirectory("record_audit_write_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir for the audit write test", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	/**
	 * Each test starts from an empty record state.
	 */
	@BeforeEach
	void cleanRecords() {
		jdbc.update("DELETE FROM record");
	}

	@Test
	void aLogEventWritesTheRecordWithTheActorAndTheNoteShape() {
		long actorId = saveUser("carol");

		inTransaction(() -> auditService.log(userById(actorId), "post.create", "Created the water post"));
		inTransaction(() -> auditService.log(null, "login", null));

		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM record", Integer.class));

		// The user-scoped event: the action as event, the person on the typed actor edge,
		// the free text wrapped in the shared note shape.
		JsonNode created = recordFor("post.create");
		assertEquals("post.create", created.get("event").asText());
		assertEquals(actorId, created.get("actor").asLong());
		assertEquals("Created the water post", created.get("details").get("note").asText());
		assertTrue(created.get("occurred") != null && !created.get("occurred").isNull());

		// The system event: a null actor and a null details (a note-less audit row).
		JsonNode system = recordFor("login");
		assertEquals("login", system.get("event").asText());
		assertTrue(system.get("actor").isNull());
		assertTrue(system.get("details").isNull(), "a note-less audit row has no details");
	}

	@Test
	void aRolledBackBusinessOperationDropsItsRecord() {
		long actorId = saveUser("editor");

		DefaultTransactionDefinition definition = new DefaultTransactionDefinition();
		TransactionStatus status = transactionManager.getTransaction(definition);
		try {
			auditService.log(userById(actorId), "post.create", "about to roll back");
			throw new IllegalStateException("simulated business failure");
		}
		catch (IllegalStateException e) {
			transactionManager.rollback(status);
		}

		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM record", Integer.class));
	}

	/**
	 * Runs the audit write inside a transaction (production semantics: one commit unit).
	 */
	private void inTransaction(Runnable write) {
		DefaultTransactionDefinition definition = new DefaultTransactionDefinition();
		TransactionStatus status = transactionManager.getTransaction(definition);
		try {
			write.run();
			transactionManager.commit(status);
		}
		catch (RuntimeException e) {
			transactionManager.rollback(status);
			throw e;
		}
	}

	private long saveUser(String username) {
		// Person-primary (6.1 slice 18): the account is a person row — raw SQL, since the
		// legacy user table (and its JPA repository) is gone.
		Long id = jdbc.queryForObject("SELECT nextval(pg_get_serial_sequence('person', 'id'))", Long.class);
		jdbc.update(
				"INSERT INTO person (id, name, password, permissions, registered, updated) OVERRIDING SYSTEM VALUE"
						+ " VALUES (?, ?::jsonb, ?::jsonb, ?::jsonb, now(), now())",
				id, "{\"login\":\"" + username + "\"}", "{\"algorithm\":\"bcrypt\",\"hash\":\"$2a$10$test-hash\"}",
				"{\"role\":\"editor\",\"active\":true,\"parent\":false}");
		return id;
	}

	/** The account shape by id (for the audit write's actor reference). */
	private User userById(long id) {
		User u = new User();
		u.setId(id);
		return u;
	}

	/** The record row a given event name was recorded as (one per event in this test). */
	private JsonNode recordFor(String event) {
		String json = jdbc.queryForObject("SELECT row_to_json(record) FROM record WHERE event = ?", String.class,
				event);
		try {
			return mapper.readTree(json);
		}
		catch (Exception e) {
			throw new IllegalStateException("record row is not valid JSON: " + json, e);
		}
	}

}

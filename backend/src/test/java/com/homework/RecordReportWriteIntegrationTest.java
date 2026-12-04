package com.homework;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Post;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.product.ProductWrites;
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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The awareness report's record-model write end-to-end on real Postgres: the
 * {@code ReportService} task-proof clear re-records the checklist state as one
 * append-only {@code state} record (the TaskStateRecorder shape — the answers with the
 * offending proofId nulled, the assignmentId) in the caller's transaction. The checklist
 * state lives only in {@code record}, so the test seeds the prior state as a state
 * record; a rolled-back business operation records nothing.
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@link RecordAuditWriteIntegrationTest}:
 *
 * <pre>
 * mvn test -Dtest=RecordReportWriteIntegrationTest -Dbackend.integration=true
 * </pre>
 *
 * <p>
 * It uses a throwaway database (ddl-auto create-drop creates the 5-table model's tables)
 * and starts every test from an empty record state.
 */
@SpringBootTest
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class RecordReportWriteIntegrationTest {

	@Autowired
	private ReportService reportService;

	@Autowired
	private ProductWrites productWrites;

	@Autowired
	private AssignmentWrites assignmentWrites;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private JdbcTemplate jdbc;

	private final ObjectMapper mapper = new ObjectMapper();

	private static final UUID TASK_ONE = UUID.fromString("11111111-1111-1111-1111-111111111111");

	private static final UUID TASK_TWO = UUID.fromString("22222222-2222-2222-2222-222222222222");

	private static final UUID PROOF_CLEAR = UUID.fromString("42424242-4242-4242-4242-424242424242");

	private static final UUID PROOF_KEEP = UUID.fromString("77777777-7777-7777-7777-777777777777");

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "record_report_write_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the report write test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
		// No seeded content: the rows asserted below are the test's own only.
		registry.add("app.seed.enabled", () -> "false");
	}

	/** Each test starts from an empty record table. */
	@BeforeEach
	void cleanRecords() {
		jdbc.update("DELETE FROM record");
	}

	@Test
	void theProofClearRecordsTheStateWithTheProofNulled() {
		long doerId = saveUser("doer");
		UUID errandId = saveErrand(ErrandKind.SIMPLE, doerId);
		UUID assignmentId = bridge(errandId);
		// The prior checklist state — the record model's current state.
		seedState(assignmentId, doerId, "[{\"id\":\"" + TASK_ONE + "\",\"done\":true,\"proofId\":\"" + PROOF_CLEAR
				+ "\"},{\"id\":\"" + TASK_TWO + "\",\"done\":false,\"proofId\":\"" + PROOF_KEEP + "\"}]");

		inTransaction(() -> reportService.clearTaskProofForPost(PROOF_CLEAR));

		// The 5-table fact: the checklist state re-recorded in the re-pointed detail
		// read's shape (details.answers the rewritten array), the doer on the typed
		// actor edge, the offending proof nulled and the other entry intact.
		JsonNode recorded = newestState(assignmentId);
		assertEquals("state", recorded.get("event").asText());
		assertEquals(doerId, recorded.get("actor").asLong());
		assertTrue(recorded.hasNonNull("occurred"), "occurred is set");
		JsonNode recAnswers = recorded.get("details").get("answers");
		assertEquals(TASK_ONE.toString(), recAnswers.get(0).get("id").asText());
		assertEquals(true, recAnswers.get(0).get("done").asBoolean());
		assertTrue(recAnswers.get(0).get("proofId").isNull());
		assertEquals(PROOF_KEEP.toString(), recAnswers.get(1).get("proofId").asText());
		assertEquals(assignmentId.toString(), recorded.get("details").get("assignmentId").asText());
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM record", Integer.class),
				"the prior state + the re-recorded clear");
	}

	@Test
	void theHabitResetRecordsItsOwnResetEvent() {
		long doerId = saveUser("doer");
		UUID errandId = saveErrand(ErrandKind.HABIT, doerId);
		UUID assignmentId = bridge(errandId);
		// The habit state — the record model's current state (score the current
		// streak, total the longest).
		jdbc.update(
				"INSERT INTO record (id, event, actor, details, occurred)"
						+ " VALUES (?, 'state', ?, ?::jsonb, '2026-01-01T00:00:00Z'::timestamptz)",
				UUID.randomUUID(), doerId, "{\"score\":2,\"total\":3,\"assignmentId\":\"" + assignmentId + "\"}");

		inTransaction(() -> reportService.resetHabitOnReportDeleted(errandId));

		// The 5-table fact: its own `reset` event (never a `state` one — the tick-day
		// derivation counts those), the cleared flag in details, the streak shape kept.
		UUID resetRecord = jdbc.queryForObject("SELECT id FROM record WHERE event = 'reset'", UUID.class);
		JsonNode recorded = json(
				jdbc.queryForObject("SELECT row_to_json(record) FROM record WHERE id = ?", String.class, resetRecord));
		assertEquals(doerId, recorded.get("actor").asLong());
		assertTrue(recorded.get("details").get("updatedAt").isNull(), "the reset carries the cleared flag");
		assertEquals(2.0, recorded.get("details").get("score").asDouble());
		assertEquals(3, recorded.get("details").get("total").asInt());
		assertEquals(assignmentId.toString(), recorded.get("details").get("assignmentId").asText());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM record WHERE event = 'state'", Integer.class),
				"the reset is its own event, not a state rewrite");
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM record", Integer.class),
				"the state record + the reset record");
	}

	@Test
	void aRolledBackProofClearRecordsNothing() {
		long doerId = saveUser("doer");
		UUID errandId = saveErrand(ErrandKind.SIMPLE, doerId);
		UUID assignmentId = bridge(errandId);
		seedState(assignmentId, doerId,
				"[{\"id\":\"" + TASK_ONE + "\",\"done\":true,\"proofId\":\"" + PROOF_CLEAR + "\"}]");

		DefaultTransactionDefinition definition = new DefaultTransactionDefinition();
		TransactionStatus status = transactionManager.getTransaction(definition);
		try {
			reportService.clearTaskProofForPost(PROOF_CLEAR);
			throw new IllegalStateException("simulated business failure");
		}
		catch (IllegalStateException e) {
			transactionManager.rollback(status);
		}

		// The prior state is untouched and nothing was recorded.
		JsonNode state = newestState(assignmentId);
		assertEquals(PROOF_CLEAR.toString(), state.get("details").get("answers").get(0).get("proofId").asText());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM record", Integer.class),
				"the rolled-back clear recorded nothing");
	}

	/**
	 * Runs the report write inside a transaction (production semantics: one commit unit).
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
		// The account is a person row (person-primary — raw SQL insert).
		Long id = jdbc.queryForObject("SELECT nextval(pg_get_serial_sequence('person', 'id'))", Long.class);
		jdbc.update(
				"INSERT INTO person (id, name, password, permissions, registered, updated) OVERRIDING SYSTEM VALUE"
						+ " VALUES (?, ?::jsonb, ?::jsonb, ?::jsonb, now(), now())",
				id, "{\"login\":\"" + username + "\"}", "{\"algorithm\":\"bcrypt\",\"hash\":\"$2a$10$test-hash\"}",
				"{\"role\":\"editor\",\"active\":true,\"parent\":false}");
		return id;
	}

	private UUID saveErrand(ErrandKind kind, long doerId) {
		// The errand's base row is a product row — the id comes from the post_id_seq
		// sequence and the write goes through the shared write path; the ticket (the
		// doer's assignment) is its sibling row.
		Post p = new Post();
		p.setId(productWrites.nextPostId());
		p.setTitle("Ticket " + kind);
		p.setAuthorId(doerId);
		java.time.Instant now = java.time.Instant.now();
		p.setCreatedAt(now);
		p.setUpdatedAt(now);
		productWrites.writePost(p);
		Errand ticket = new Errand();
		ticket.setId(p.getId());
		ticket.setKind(kind);
		ticket.setAssigneeId(doerId);
		ticket.setAuthorId(doerId);
		ticket.setTitle(p.getTitle());
		ticket.setCreatedAt(now);
		ticket.setUpdatedAt(now);
		assignmentWrites.writeErrand(ticket);
		return p.getId();
	}

	/**
	 * The assignment ticket the state record's assignmentId names (resolved by its base).
	 */
	private UUID bridge(UUID errandId) {
		return jdbc.queryForObject("SELECT a.id FROM assignment a WHERE a.references #>> '{base,0}' = ?", UUID.class,
				errandId.toString());
	}

	/** The prior checklist state as a state record (the record model's current state). */
	private void seedState(UUID assignmentId, long actor, String answers) {
		jdbc.update(
				"INSERT INTO record (id, event, actor, details, occurred)"
						+ " VALUES (?, 'state', ?, ?::jsonb, '2026-01-01T00:00:00Z'::timestamptz)",
				UUID.randomUUID(), actor, "{\"answers\":" + answers + ",\"assignmentId\":\"" + assignmentId + "\"}");
	}

	/** The newest state record for the assignment (the checklist's current state). */
	private JsonNode newestState(UUID assignmentId) {
		String json = jdbc.queryForObject(
				"SELECT row_to_json(r) FROM record r WHERE r.event = 'state' AND r.details->>'assignmentId' = ?"
						+ " ORDER BY r.occurred DESC LIMIT 1",
				String.class, assignmentId.toString());
		try {
			return mapper.readTree(json);
		}
		catch (Exception e) {
			throw new IllegalStateException("record row is not valid JSON: " + json, e);
		}
	}

	/**
	 * Parses a JSON string column (a malformed value is a test failure, not a silent
	 * pass).
	 */
	private JsonNode json(String raw) {
		try {
			return mapper.readTree(raw);
		}
		catch (Exception e) {
			throw new IllegalStateException("column is not valid JSON: " + raw, e);
		}
	}

}

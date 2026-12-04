package com.homework.migration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Post;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.HabitRecorder;
import com.homework.support.TestFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The recurring (habit) lifecycle end-to-end on real Postgres: a habit tick lands as one
 * {@code proof} product (the habit's title as name, the doer in authors, the evidence
 * post's product as a references link) plus one append-only {@code completion} record
 * whose <b>streak is derived from records</b> (the consecutive-day run of the
 * assignment's tick days — the live {@code completion} events and the {@code state}
 * records, read from the {@code record} table). The prior tick is seeded as a
 * {@code state} record (the history the streak must be derived from); the live record is
 * identified by its event and assignment. A gap resets the streak to one; a second tick
 * appends fresh rows; nothing is updated.
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@code SubmitRecorderIntegrationTest}:
 *
 * <pre>
 * mvn test -Dtest=HabitRecorderIntegrationTest -Dbackend.integration=true
 * </pre>
 */
@SpringBootTest
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class HabitRecorderIntegrationTest {

	@Autowired
	private ProductWrites productWrites;

	@Autowired
	private AssignmentWrites assignmentWrites;

	@Autowired
	private HabitRecorder recorder;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ObjectMapper mapper;

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "habit_recorder_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the habit recorder test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
		// No seeded content: every asserted row is the test's own.
		registry.add("app.seed.enabled", () -> "false");
		String uploadDir;
		try {
			uploadDir = java.nio.file.Files.createTempDirectory("habit_recorder_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	@Test
	void aHabitTickBecomesAProofProductPlusACompletionRecordAndNeverDoubles() {
		// The current shape: owner + kid are person rows, the HABIT errand is its
		// product base row + assignment ticket (both through the write path), the
		// evidence its own product base row — and the prior tick is a state record
		// (the history the streak derives from).
		Long ownerId = TestFixtures.person(jdbc, "habit_recorder_owner", "EDITOR");
		Long kidId = TestFixtures.person(jdbc, "habit_recorder_kid", "READER");
		Instant now = Instant.now();
		Post base = new Post();
		base.setId(productWrites.nextPostId());
		base.setTitle("Daily reading");
		base.setContent("Read the chapter.");
		base.setAuthorId(ownerId);
		base.setCreatedAt(now);
		base.setUpdatedAt(now);
		productWrites.writePost(base);
		UUID errandId = base.getId();
		Post evidence = new Post();
		evidence.setId(productWrites.nextPostId());
		evidence.setTitle("Proof: read chapter");
		evidence.setContent("Read it — page 12.");
		evidence.setAuthorId(kidId);
		evidence.setCreatedAt(now);
		evidence.setUpdatedAt(now);
		productWrites.writePost(evidence);
		UUID proofPostId = evidence.getId();
		Errand ticket = new Errand();
		ticket.setId(errandId);
		ticket.setKind(ErrandKind.HABIT);
		ticket.setAssigneeId(kidId);
		ticket.setAuthorId(ownerId);
		ticket.setTitle("Daily reading");
		ticket.setCreatedAt(now);
		ticket.setUpdatedAt(now);
		assignmentWrites.writeErrand(ticket);
		Instant yesterdayTick = Instant.parse("2026-11-15T10:00:00Z");
		UUID proofPostProduct = proofPostId; // the evidence post's id IS its product id
		UUID assignment = jdbc.queryForObject("SELECT a.id FROM assignment a WHERE a.references #>> '{base,0}' = ?",
				UUID.class, errandId.toString());

		// The prior tick as a state record — the history the live streak must be
		// derived from (the same shape HabitStateRecorder writes).
		jdbc.update(
				"INSERT INTO record (id, event, actor, details, occurred)"
						+ " VALUES (?, 'state', ?, ?::jsonb, ?::timestamptz)",
				UUID.randomUUID(), kidId, "{\"score\":1.0,\"total\":1,\"assignmentId\":\"" + assignment + "\"}",
				java.sql.Timestamp.from(yesterdayTick));

		// The prior tick is a state record for this assignment.
		assertEquals(1,
				jdbc.queryForObject(
						"SELECT count(*) FROM record WHERE event = 'state' AND details->>'assignmentId' = ?",
						Integer.class, assignment.toString()),
				"the prior tick is seeded as a state record");

		// Tick one (today, 2026-11-16): the response lands as a proof product +
		// a completion record, and the streak derives from records (yesterday's
		// state day + today = 2), not from the passed counter.
		Instant tickOne = Instant.parse("2026-11-16T10:00:00Z");
		recorder.recordHabitTick(errandId, kidId, proofPostId, "Daily reading", 99, tickOne);

		assertEquals(1,
				jdbc.queryForObject("SELECT count(*) FROM product WHERE kinds @> '\"proof\"'::jsonb", Integer.class),
				"one proof product per tick");
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM record WHERE event = 'completion'", Integer.class),
				"one completion record per tick");

		// The record: the doer on the typed actor edge, the streak derived from
		// records (never the 99 fallback), both proof references + the
		// assignmentId, occurred set. Identified by event + assignment.
		UUID tickOneRecord = jdbc.queryForObject(
				"SELECT id FROM record WHERE event = 'completion' AND details->>'assignmentId' = ? ORDER BY occurred LIMIT 1",
				UUID.class, assignment.toString());
		JsonNode record = row("record", tickOneRecord);
		assertEquals("completion", record.get("event").asText());
		assertEquals(kidId, record.get("actor").asLong());
		assertTrue(record.hasNonNull("occurred"), "occurred is set");
		JsonNode details = record.get("details");
		assertEquals(2, details.get("streak").asInt(), "streak = yesterday's record day + today");
		assertEquals(proofPostId.toString(), details.get("proofPostId").asText());
		assertEquals(assignment.toString(), details.get("assignmentId").asText());
		assertTrue(details.hasNonNull("proofProductId"), "the proof product id is referenced");

		// The proof product: the habit's title as name, the doer as author, the
		// evidence post's product as a references link.
		JsonNode proof = row("product", jdbc.queryForObject(
				"SELECT id FROM product WHERE kinds @> '\"proof\"'::jsonb ORDER BY created, id", UUID.class));
		assertEquals("Daily reading", proof.get("name").asText());
		assertEquals(kidId, proof.get("authors").get(0).asLong());
		assertEquals(proofPostProduct.toString(), proof.get("references").get("links").get(0).asText());

		// Tick two after a gap (2026-11-19): a fresh product + record, and the
		// streak resets to one (2026-11-17/18 have no tick day).
		Instant tickTwo = Instant.parse("2026-11-19T10:00:00Z");
		recorder.recordHabitTick(errandId, kidId, proofPostId, "Daily reading", 3, tickTwo);

		assertEquals(2,
				jdbc.queryForObject("SELECT count(*) FROM product WHERE kinds @> '\"proof\"'::jsonb", Integer.class),
				"a second tick appends a proof product");
		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM record WHERE event = 'completion'", Integer.class),
				"a second tick appends a completion record");
		UUID tickTwoRecord = jdbc.queryForObject(
				"SELECT id FROM record WHERE event = 'completion' AND details->>'assignmentId' = ? ORDER BY occurred DESC LIMIT 1",
				UUID.class, assignment.toString());
		assertEquals(1,
				jdbc.queryForObject("SELECT details->>'streak' FROM record WHERE id = ?", Integer.class, tickTwoRecord),
				"the gap resets the derived streak to one");
		assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM record", Integer.class),
				"the state record + two completion records");
	}

	private JsonNode row(String table, UUID id) {
		String json = jdbc.queryForObject("SELECT row_to_json(t) FROM " + table + " t WHERE id = ?", String.class, id);
		try {
			return mapper.readTree(json);
		}
		catch (Exception e) {
			throw new IllegalStateException(table + " row is not valid JSON: " + json, e);
		}
	}

}

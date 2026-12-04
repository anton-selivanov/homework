package com.homework.migration;

import com.homework.entity.Assignment;
import com.homework.entity.Product;
import com.homework.repository.AssignmentRepository;
import com.homework.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The perf objects (see {@code docs/DATA_MODEL.md} §4.6) end-to-end on real Postgres:
 * after boot the {@code public}-schema perf objects — the {@code perf_product_by_subject}
 * GIN and the {@code assignment.perf_due} generated column (+ {@code perf_assignment_due}
 * b-tree) — are all in place; the generated column is truly generated (tracks
 * {@code specs.due}, including on update, null when absent); the two hot queries — the
 * {@code subjects @> '[id]'} curriculum containment and the due range — are answered
 * through the perf objects (with sequential scans disabled, {@code EXPLAIN} plans on both
 * indexes); and a second run of the migrator changes nothing.
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@code ProductBackfillIntegrationTest}:
 *
 * <pre>
 * mvn test -Dtest=PerfSchemaIntegrationTest -Dbackend.integration=true
 * </pre>
 */
@SpringBootTest
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class PerfSchemaIntegrationTest {

	@Autowired
	private PerfSchemaMigrator migrator;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private AssignmentRepository assignmentRepository;

	@Autowired
	private ProductRepository productRepository;

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "perf_schema_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the perf schema test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
		// No seeded content: every asserted row is the test's own.
		registry.add("app.seed.enabled", () -> "false");
		// Isolate upload storage in a throwaway temp dir (see
		// ProductBackfillIntegrationTest) —
		// the Rule C orphan cleanup must never see the repository's uploads/ dir.
		String uploadDir;
		try {
			uploadDir = java.nio.file.Files.createTempDirectory("perf_schema_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	@Test
	void perfObjectsServeTheHotQueriesAndReRunningChangesNothing() {
		// ------------------------------------------------- the objects exist
		assertTrue(indexExists("perf_product_by_subject"), "the product subjects GIN must exist");
		assertTrue(indexExists("perf_assignment_due"), "the assignment due b-tree must exist");
		assertEquals("ALWAYS",
				jdbc.queryForObject("SELECT is_generated FROM information_schema.columns"
						+ " WHERE table_name = 'assignment' AND column_name = 'perf_due'", String.class),
				"perf_due must be a generated (ALWAYS) column");
		// ------------------------------------------------- the generated column tracks
		// specs.due
		jdbc.update(
				"INSERT INTO person (id, name, password, permissions, registered)"
						+ " VALUES (9001, ?::jsonb, ?::jsonb, ?::jsonb, now())",
				"{\"login\":\"perf_test\"}", "{\"algorithm\":\"bcrypt\",\"hash\":\"x\"}", "{\"role\":\"EDITOR\"}");
		Instant due = Instant.parse("2026-12-01T09:00:00Z");
		UUID withDue = UUID.randomUUID();
		UUID withoutDue = UUID.randomUUID();
		jdbc.update(
				"INSERT INTO assignment (id, kinds, authors, assignee, specs, created, updated)"
						+ " VALUES (?, ?::jsonb, ?::jsonb, 9001, ?::jsonb, now(), now())",
				withDue, "[\"task-do\"]", "[9001]", "{\"due\":\"" + due + "\"}");
		jdbc.update(
				"INSERT INTO assignment (id, kinds, authors, assignee, specs, created, updated)"
						+ " VALUES (?, ?::jsonb, ?::jsonb, 9001, ?::jsonb, now(), now())",
				withoutDue, "[\"habit\"]", "[9001]", "{}");

		assertEquals(Timestamp.from(due),
				jdbc.queryForObject("SELECT perf_due FROM assignment WHERE id = ?", Timestamp.class, withDue),
				"perf_due must be generated from specs.due");
		assertNull(jdbc.queryForObject("SELECT perf_due FROM assignment WHERE id = ?", Timestamp.class, withoutDue),
				"perf_due must be null when specs has no due");

		Instant newDue = Instant.parse("2027-01-15T12:00:00Z");
		jdbc.update("UPDATE assignment SET specs = ?::jsonb WHERE id = ?", "{\"due\":\"" + newDue + "\"}", withDue);
		assertEquals(Timestamp.from(newDue),
				jdbc.queryForObject("SELECT perf_due FROM assignment WHERE id = ?", Timestamp.class, withDue),
				"perf_due must be re-derived when specs is updated");

		// The due-range hot query goes through the b-tree.
		List<Assignment> window = assignmentRepository.findDueBetween(Instant.parse("2026-12-15T00:00:00Z"),
				Instant.parse("2027-02-01T00:00:00Z"));
		assertEquals(List.of(withDue), window.stream().map(Assignment::getId).toList(),
				"the due window must contain exactly the row whose due moved into it");
		List<Assignment> outside = assignmentRepository.findDueBetween(Instant.parse("2020-01-01T00:00:00Z"),
				Instant.parse("2021-01-01T00:00:00Z"));
		assertTrue(outside.isEmpty(), "a window before any due must be empty");

		// ------------------------------------------------- the subject GIN serves the
		// containment
		UUID subject = UUID.randomUUID();
		UUID post = UUID.randomUUID();
		jdbc.update(
				"INSERT INTO product (id, kinds, name, authors, subjects, created, updated)"
						+ " VALUES (?, ?::jsonb, 'Perf subject', ?::jsonb, '[]', now(), now())",
				subject, "[\"subject\"]", "[9001]");
		jdbc.update(
				"INSERT INTO product (id, kinds, name, authors, subjects, created, updated)"
						+ " VALUES (?, ?::jsonb, 'Perf post', ?::jsonb, ?::jsonb, now(), now())",
				post, "[\"post\"]", "[9001]", "[\"" + subject + "\"]");
		List<Product> filed = productRepository.findByKindContainingAndSubjectContaining("[\"post\"]",
				"[\"" + subject + "\"]");
		assertEquals(List.of(post), filed.stream().map(Product::getId).toList(),
				"the subject containment must return exactly the filed post");
		List<Product> notFiled = productRepository.findByKindContainingAndSubjectContaining("[\"post\"]",
				"[\"" + UUID.randomUUID() + "\"]");
		assertTrue(notFiled.isEmpty(), "a subject the post is not filed under must match nothing");

		// ------------------------------------------------- EXPLAIN: the queries plan on
		// the perf objects
		String subjectPlan = plan("SELECT * FROM product WHERE kinds @> CAST('[\"post\"]' AS jsonb)"
				+ " AND subjects @> CAST('[\"" + subject + "\"]' AS jsonb)");
		assertTrue(subjectPlan.contains("perf_product_by_subject"),
				"the containment must plan on the GIN: " + subjectPlan);
		String duePlan = plan("SELECT * FROM assignment WHERE perf_due BETWEEN"
				+ " '2026-12-15T00:00:00Z'::timestamptz AND '2027-02-01T00:00:00Z'::timestamptz");
		assertTrue(duePlan.contains("perf_assignment_due"), "the due range must plan on the b-tree: " + duePlan);

		// ------------------------------------------------- a second run changes nothing
		int assignmentsBefore = jdbc.queryForObject("SELECT count(*) FROM assignment", Integer.class);
		int productsBefore = jdbc.queryForObject("SELECT count(*) FROM product", Integer.class);
		migrator.run(null);
		assertEquals(assignmentsBefore, jdbc.queryForObject("SELECT count(*) FROM assignment", Integer.class));
		assertEquals(productsBefore, jdbc.queryForObject("SELECT count(*) FROM product", Integer.class));
		assertTrue(indexExists("perf_product_by_subject") && indexExists("perf_assignment_due"),
				"re-running must not drop or duplicate the perf indexes");
	}

	/** Whether the perf index exists. */
	private boolean indexExists(String name) {
		Boolean exists = jdbc.queryForObject("SELECT to_regclass('public.' || ?) IS NOT NULL", Boolean.class, name);
		return Boolean.TRUE.equals(exists);
	}

	/**
	 * The query plan with sequential scans disabled — the way to prove the perf index is
	 * what a hot query can use, regardless of the (tiny) table size.
	 */
	private String plan(String sql) {
		jdbc.execute("SET enable_seqscan = off");
		try {
			return String.join("\n", jdbc.queryForList("EXPLAIN " + sql, String.class));
		}
		finally {
			jdbc.execute("RESET enable_seqscan");
		}
	}

}

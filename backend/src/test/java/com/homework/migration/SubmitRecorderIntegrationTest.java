package com.homework.migration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Post;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.SubmitRecorder;
import com.homework.support.TestFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The quiz-take lifecycle end-to-end on real Postgres: a quiz take lands as one
 * {@code answer} product (prompt as name, the value in specs, the doer in authors, the
 * question product as a references link) plus one append-only {@code submission} record
 * (score/total/answers-by-product-id + assignmentId/productId). The take is identified by
 * its event and assignment. A re-submit appends fresh rows; nothing is updated.
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@code RecordBackfillIntegrationTest}:
 *
 * <pre>
 * mvn test -Dtest=SubmitRecorderIntegrationTest -Dbackend.integration=true
 * </pre>
 */
@SpringBootTest
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class SubmitRecorderIntegrationTest {

	@Autowired
	private ProductWrites productWrites;

	@Autowired
	private AssignmentWrites assignmentWrites;

	@Autowired
	private SubmitRecorder recorder;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ObjectMapper mapper;

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "submit_recorder_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the submit recorder test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
		// No seeded content: every asserted row is the test's own.
		registry.add("app.seed.enabled", () -> "false");
		String uploadDir;
		try {
			uploadDir = java.nio.file.Files.createTempDirectory("submit_recorder_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	@Test
	void aQuizTakeBecomesAnswerProductsPlusASubmissionRecordAndNeverDoubles() {
		// The current shape: owner + kid are person rows, the quiz bank + its
		// question are product rows (the write path), the QUIZ errand its product
		// base row + assignment ticket.
		Long ownerId = TestFixtures.person(jdbc, "submit_recorder_owner", "EDITOR");
		Long kidId = TestFixtures.person(jdbc, "submit_recorder_kid", "READER");
		Instant now = Instant.now();
		UUID quizId = productWrites.nextQuizId();
		Quiz quiz = new Quiz();
		quiz.setId(quizId);
		quiz.setTitle("Capital quiz bank");
		productWrites.writeQuiz(quiz);
		UUID questionId = productWrites.nextQuestionId();
		QuizQuestion question = new QuizQuestion();
		question.setId(questionId);
		question.setPrompt("Name the capital of France");
		question.setType(QuizQuestionType.TEXT);
		productWrites.writeQuestion(quizId, question);
		Post base = new Post();
		base.setId(productWrites.nextPostId());
		base.setTitle("Capital quiz");
		base.setContent("Answer every question.");
		base.setAuthorId(ownerId);
		base.setCreatedAt(now);
		base.setUpdatedAt(now);
		productWrites.writePost(base);
		UUID errandId = base.getId();
		Errand ticket = new Errand();
		ticket.setId(errandId);
		ticket.setKind(ErrandKind.QUIZ);
		ticket.setAssigneeId(kidId);
		ticket.setAuthorId(ownerId);
		ticket.setQuizId(quizId);
		ticket.setTitle("Capital quiz");
		ticket.setCreatedAt(now);
		ticket.setUpdatedAt(now);
		assignmentWrites.writeErrand(ticket);
		UUID questionProduct = questionId; // the question's id IS its product id
		UUID quizProduct = quizId; // the quiz's id IS its product id
		UUID assignment = jdbc.queryForObject("SELECT a.id FROM assignment a WHERE a.references #>> '{base,0}' = ?",
				UUID.class, errandId.toString());

		// Take one: the response lands as a product (the answer) + a record
		// (the submission fact).
		Instant tookAt = Instant.parse("2026-11-15T10:00:00Z");
		recorder.recordQuizTake(errandId, kidId, quizId,
				List.of(new SubmitRecorder.SubmittedAnswer(questionId, "Paris")),
				Map.of(questionId, "Name the capital of France"), 1.0, 1, tookAt);

		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM record", Integer.class),
				"the take lands as exactly one submission record");
		assertEquals(1,
				jdbc.queryForObject("SELECT count(*) FROM product WHERE kinds @> '\"answer\"'::jsonb", Integer.class),
				"one answer product per answered question");

		// The record: the doer on the typed actor edge, the fact + both
		// references in details (the answer keyed by its PRODUCT id), occurred set.
		// Identified by event + assignment.
		UUID takeOneRecord = jdbc.queryForObject(
				"SELECT id FROM record WHERE event = 'submission' AND details->>'assignmentId' = ? ORDER BY occurred LIMIT 1",
				UUID.class, assignment.toString());
		JsonNode record = row("record", takeOneRecord);
		assertEquals("submission", record.get("event").asText());
		assertEquals(kidId, record.get("actor").asLong());
		assertTrue(record.hasNonNull("occurred"), "occurred is set");
		JsonNode details = record.get("details");
		assertEquals(1.0, details.get("score").asDouble());
		assertEquals(1, details.get("total").asInt());
		assertEquals(questionProduct.toString(), details.get("answers").get(0).get("productId").asText());
		assertEquals("Paris", details.get("answers").get(0).get("value").asText());
		assertEquals(assignment.toString(), details.get("assignmentId").asText());
		assertEquals(quizProduct.toString(), details.get("productId").asText());

		// The answer product: prompt as name, the value in specs, the doer as
		// author, the question product as a references link.
		JsonNode answer = row("product", firstAnswerId());
		assertEquals("Name the capital of France", answer.get("name").asText());
		assertEquals("Paris", answer.get("specs").get("value").asText());
		assertEquals(kidId, answer.get("authors").get(0).asLong());
		assertEquals(questionProduct.toString(), answer.get("references").get("links").get(0).asText());

		// Re-submit: a fresh product + record (append-only — nothing updated).
		recorder.recordQuizTake(errandId, kidId, quizId,
				List.of(new SubmitRecorder.SubmittedAnswer(questionId, "Paris")),
				Map.of(questionId, "Name the capital of France"), 1.0, 1, tookAt.plusSeconds(60));

		assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM record", Integer.class),
				"re-submit appends a record");
		assertEquals(2,
				jdbc.queryForObject("SELECT count(*) FROM product WHERE kinds @> '\"answer\"'::jsonb", Integer.class),
				"re-submit appends an answer product");
		assertEquals(2, jdbc.queryForObject(
				"SELECT count(*) FROM record WHERE event = 'submission' AND details @> '{\"score\":1.0}'::jsonb",
				Integer.class), "both takes carry the score fact");
	}

	private UUID firstAnswerId() {
		return jdbc.queryForObject("SELECT id FROM product WHERE kinds @> '\"answer\"'::jsonb ORDER BY created, id",
				UUID.class);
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

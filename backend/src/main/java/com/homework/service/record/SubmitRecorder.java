package com.homework.service.record;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.homework.productkinds.AnswerKind;
import com.homework.productkinds.AnswerSpec;
import com.homework.productkinds.SpecValidator;
import com.homework.service.assignment.AssignmentIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The quiz-take live writer: the assignee's response is a <b>product</b> — one
 * {@code answer} per answered question (the value in the registry-governed {@code specs},
 * the question as a {@code references} link) — plus a <b>record</b>: one append-only
 * {@code submission} fact carrying the score, the total, and the per-question answers
 * keyed by their question product ids (the question's id IS its product id — no mapping).
 * See {@code docs/DATA_MODEL.md} §6 (P5) and §4.4.
 *
 * <p>
 * The call site runs inside the submission's transaction
 * ({@code ErrandQuizService.submitQuiz}), so the answer products and the submission
 * record commit or roll back with the business operation — the record is the work
 * history.
 *
 * <p>
 * Append-only (P6/D8): a re-submit adds new answer products and a new record; nothing
 * here is ever updated or removed.
 */
@Component
public class SubmitRecorder {

	private static final Logger log = LoggerFactory.getLogger(SubmitRecorder.class);

	/** The {@code kinds} column value of an answer product. */
	private static final String KINDS = "[\"answer\"]";

	private final JdbcTemplate jdbcTemplate;

	private final ObjectMapper objectMapper;

	private final AssignmentIds assignmentIds;

	private final RecordStore recordStore;

	public SubmitRecorder(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, AssignmentIds assignmentIds,
			RecordStore recordStore) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
		this.assignmentIds = assignmentIds;
		this.recordStore = recordStore;
	}

	/**
	 * One submitted answer: the question id plus its value (the free text, or the chosen
	 * option).
	 */
	public record SubmittedAnswer(UUID questionId, String value) {

	}

	/**
	 * Records a quiz take: one {@code answer} product per answered question (the question
	 * as a references link, the doer as author), then one append-only {@code submission}
	 * record (score + total + per-question answers, plus the {@code assignmentId} /
	 * {@code productId}). A no-op when the 5-table targets are absent (a unit-test
	 * database without them).
	 * @param errandId the errand (its post base) the take belongs to (the
	 * {@code assignmentId} reference)
	 * @param doerId the assignee — the typed person edge (the record's actor and the
	 * answers' author)
	 * @param quizId the linked quiz's id (the {@code productId} reference), or null
	 * @param answers the submitted answers (≥ 1 — the write path validates)
	 * @param questionPrompts question id → prompt (each answer product's {@code name});
	 * the absent ones are name-less
	 * @param score the take's score
	 * @param total the number of answered questions
	 * @param occurred the submission time ({@code occurred} is NOT NULL)
	 */
	public void recordQuizTake(UUID errandId, Long doerId, UUID quizId, List<SubmittedAnswer> answers,
			Map<UUID, String> questionPrompts, double score, int total, Instant occurred) {
		for (SubmittedAnswer answer : answers) {
			insertAnswerProduct(answer, doerId, questionPrompts.get(answer.questionId()), occurred);
		}
		recordStore.insert(UUID.randomUUID(), RecordEvents.SUBMISSION, doerId,
				details(errandId, quizId, answers, score, total), occurred);
		log.info("Quiz take on errand {} recorded: {} answer product(s) + a submission record", errandId,
				answers.size());
	}

	/**
	 * One answered question → one {@code ["answer"]} product: the prompt as {@code name},
	 * the kind-validated {@code specs = { value }} (D22), the doer in {@code authors},
	 * and the question as a references link (its id IS its product id). A fresh UUID — a
	 * genuinely new product.
	 */
	private void insertAnswerProduct(SubmittedAnswer answer, Long doerId, String questionPrompt, Instant occurred) {
		AnswerSpec spec = new AnswerSpec(answer.value());
		JsonNode specs = objectMapper.valueToTree(spec);
		SpecValidator.requireValid(objectMapper, new AnswerKind(), specs);
		String references = null;
		if (answer.questionId() != null) {
			references = objectMapper.createObjectNode()
				.set("links", objectMapper.createArrayNode().add(answer.questionId().toString()))
				.toString();
		}
		jdbcTemplate.update(
				"INSERT INTO product (id, kinds, name, body, authors, subjects, \"references\", specs, created, updated)"
						+ " VALUES (?, ?::jsonb, ?, ?, ?::jsonb, '[]'::jsonb, ?::jsonb, ?::jsonb, ?::timestamptz, ?::timestamptz)",
				UUID.randomUUID(), KINDS, questionPrompt, null, doerId == null ? "[]" : "[" + doerId + "]", references,
				specs.toString(), Timestamp.from(occurred), Timestamp.from(occurred));
	}

	/**
	 * The {@code details} for the {@code submission}: the fact itself ({@code score} /
	 * {@code total} / the per-question {@code answers} — each question's product id (its
	 * own id) plus its value) and its references ({@code assignmentId} /
	 * {@code productId}) — the same shape the read side parses.
	 */
	private String details(UUID errandId, UUID quizId, List<SubmittedAnswer> answers, double score, int total) {
		ObjectNode d = objectMapper.createObjectNode();
		d.put("score", score);
		d.put("total", total);
		ArrayNode arr = d.putArray("answers");
		for (SubmittedAnswer answer : answers) {
			ObjectNode item = arr.addObject();
			item.put("questionId", answer.questionId().toString());
			item.put("productId", answer.questionId().toString());
			if (answer.value() != null) {
				item.put("value", answer.value());
			}
		}
		UUID assignmentId = assignmentIds.assignmentIdFor(errandId);
		if (assignmentId != null) {
			d.put("assignmentId", assignmentId.toString());
		}
		if (quizId != null) {
			d.put("productId", quizId.toString());
		}
		return d.toString();
	}

}

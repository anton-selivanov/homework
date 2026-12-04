package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.service.assignment.AssignmentIds;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The ball-lifecycle live writer (refactor plan step 3.4): a no-op when the 5-table
 * targets are absent; otherwise one {@code answer} product per answered question (prompt
 * as name, the kind-validated {@code { value }} in specs, the doer in authors, the
 * question product as a references link) plus one append-only {@code submission} record
 * (score/total/answers-by-product-id + assignmentId/productId when the maps resolve them)
 * — the doer on the typed {@code actor} edge. A re-submit appends new rows; nothing is
 * ever updated.
 */
class SubmitRecorderTest {

	private static final Instant TS = Instant.parse("2026-11-10T10:00:00Z");

	private static final UUID QUESTION_PRODUCT = UUID.fromString("11111111-1111-1111-1111-111111111111");

	private static final UUID QUIZ_PRODUCT = UUID.fromString("22222222-2222-2222-2222-222222222222");

	private static final UUID ASSIGNMENT = UUID.fromString("33333333-3333-3333-3333-333333333333");

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final ObjectMapper mapper = new ObjectMapper();

	private final SubmitRecorder recorder = new SubmitRecorder(jdbcTemplate, mapper, new AssignmentIds(jdbcTemplate),
			new RecordStore(jdbcTemplate));

	private static final UUID errandId = UUID.randomUUID();

	private static final UUID quizId = UUID.randomUUID();

	private static final UUID question1 = UUID.randomUUID();

	private static final UUID question2 = UUID.randomUUID();

	@Test
	void aNullAssignmentStillLinksTheQuestionByIdentity() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of());

		recorder.recordQuizTake(errandId, 9L, quizId, List.of(new SubmitRecorder.SubmittedAnswer(question1, "Paris")),
				Map.of(question1, "Name the capital of France"), 1.0, 1, TS);

		// Unresolved assignment: no assignmentId in the record — but the answer
		// product still links its question (identity) and the record carries the
		// question/quiz productId references.
		verify(jdbcTemplate).update(contains("INSERT INTO product"), any(UUID.class), eq("[\"answer\"]"),
				eq("Name the capital of France"), isNull(), eq("[9]"),
				argThat((String r) -> r != null && r.contains(question1.toString())), eq("{\"value\":\"Paris\"}"),
				eq(java.sql.Timestamp.from(TS)), eq(java.sql.Timestamp.from(TS)));
		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("submission"), eq(9L),
				argThat((String s) -> s.contains("\"score\":1.0") && s.contains("\"total\":1")
						&& s.contains("\"value\":\"Paris\"") && !s.contains("assignmentId")
						&& s.contains("\"productId\":\"" + question1 + "\"")),
				eq(java.sql.Timestamp.from(TS)));
	}

	@Test
	void recordsAnAnswerProductPerAnswerAndTheSubmissionRecord() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of(ASSIGNMENT));

		recorder.recordQuizTake(errandId, 9L, quizId,
				List.of(new SubmitRecorder.SubmittedAnswer(question1, "Paris"),
						new SubmitRecorder.SubmittedAnswer(question2, "Photosynthesis")),
				Map.of(question1, "Name the capital of France", question2, "What produces oxygen in plants?"), 0.75, 2,
				TS);

		// One answer product per answered question: the prompt as name, the
		// kind-validated value in specs, the doer in authors, the question
		// product as a references link (absent when the map cannot resolve it).
		verify(jdbcTemplate).update(contains("INSERT INTO product"), any(UUID.class), eq("[\"answer\"]"),
				eq("Name the capital of France"), isNull(), eq("[9]"),
				argThat((String r) -> r != null && r.contains(question1.toString())), eq("{\"value\":\"Paris\"}"),
				eq(java.sql.Timestamp.from(TS)), eq(java.sql.Timestamp.from(TS)));
		verify(jdbcTemplate).update(contains("INSERT INTO product"), any(UUID.class), eq("[\"answer\"]"),
				eq("What produces oxygen in plants?"), isNull(), eq("[9]"),
				argThat((String r) -> r != null && r.contains(question2.toString())),
				eq("{\"value\":\"Photosynthesis\"}"), eq(java.sql.Timestamp.from(TS)), eq(java.sql.Timestamp.from(TS)));

		// The submission fact: the score/total, the per-question answers keyed
		// by their product ids (the unresolvable one is value-only), plus the
		// assignment + quiz product references.
		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("submission"), eq(9L),
				argThat((String s) -> s.contains("\"score\":0.75") && s.contains("\"total\":2")
						&& s.contains("\"productId\":\"" + question1 + "\"") && s.contains("\"value\":\"Paris\"")
						&& s.contains("\"value\":\"Photosynthesis\"")
						&& s.contains("\"assignmentId\":\"" + ASSIGNMENT + "\"")
						&& s.contains("\"productId\":\"" + quizId + "\"")),
				eq(java.sql.Timestamp.from(TS)));
	}

	@Test
	void aNullDoerYieldsEmptyAuthorsAndASystemRecord() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of());

		recorder.recordQuizTake(errandId, null, quizId, List.of(new SubmitRecorder.SubmittedAnswer(question1, "Paris")),
				Map.of(), 1.0, 1, TS);

		verify(jdbcTemplate).update(contains("INSERT INTO product"), any(UUID.class), eq("[\"answer\"]"), isNull(),
				isNull(), eq("[]"), argThat((String r) -> r != null && r.contains(question1.toString())),
				eq("{\"value\":\"Paris\"}"), eq(java.sql.Timestamp.from(TS)), eq(java.sql.Timestamp.from(TS)));
		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("submission"), isNull(),
				argThat((String s) -> s.contains("\"score\":1.0")), eq(java.sql.Timestamp.from(TS)));
	}

	@Test
	void aResubmitAppendsNewRowsAndNeverUpdates() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of());

		recorder.recordQuizTake(errandId, 9L, quizId, List.of(new SubmitRecorder.SubmittedAnswer(question1, "Lyon")),
				Map.of(question1, "Name the capital of France"), 0.0, 1, TS);
		recorder.recordQuizTake(errandId, 9L, quizId, List.of(new SubmitRecorder.SubmittedAnswer(question1, "Paris")),
				Map.of(question1, "Name the capital of France"), 1.0, 1, TS);

		// Append-only (P6/D8): a fresh answer product and a fresh record per take —
		// no upserts, no updates.
		verify(jdbcTemplate, times(2)).update(contains("INSERT INTO product"), any(UUID.class), any(), any(), any(),
				any(), any(), any(), any(), any());
		verify(jdbcTemplate, times(2)).update(contains("INSERT INTO record"), any(UUID.class), any(), any(), any(),
				any());
		verify(jdbcTemplate, never()).update(contains("UPDATE"));
	}

}

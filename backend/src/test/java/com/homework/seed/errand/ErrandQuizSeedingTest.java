package com.homework.seed.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import com.homework.carrier.Quiz;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.seed.SeedData;
import com.homework.service.record.SubmitRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the QUIZ errand seeding: the quiz (question bank) is find-or-created by
 * title, its questions are seeded only on creation, the errand is pointed at the quiz,
 * and the optional pre-scored submission is recorded as one append-only submission
 * record. The bank is product-primary (refactor plan step 6.1, slice 15): the find is on
 * {@code productSource.quizzes()}, the create on the {@code productWrites} quiz path (ids
 * from the {@code quiz_id_seq}/{@code question_id_seq} sequences).
 */
class ErrandQuizSeedingTest {

	private ProductSource productSource;

	private ProductWrites productWrites;

	private SubmitRecorder submitRecorder;

	private ErrandQuizSeeding seeding;

	private final LocalDate today = LocalDate.parse("2026-01-15");

	private final UUID errandId = UUID.randomUUID();

	private final UUID subjectId = UUID.randomUUID();

	private final UUID quizId = UUID.randomUUID();

	private final UUID questionId = UUID.randomUUID();

	private final UUID existingQuizId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		submitRecorder = mock(SubmitRecorder.class);
		seeding = new ErrandQuizSeeding(productSource, productWrites, new ObjectMapper(), submitRecorder);
	}

	private SeedData.QuizSeed quiz() {
		return new SeedData.QuizSeed("Pool A", true,
				List.of(new SeedData.QuestionSeed("Q?", "CHOICE",
						List.of(new SeedData.QuestionOptionSeed("A", 0.0), new SeedData.QuestionOptionSeed("B", 1.0)),
						"PARTIAL_CREDIT")),
				new SeedData.SubmissionSeed(0.5, 2, -1));
	}

	private Errand carrier(UUID id) {
		Errand e = new Errand();
		e.setId(id);
		return e;
	}

	@Test
	void doesNothingWhenQuizIsAbsent() {
		seeding.seed(carrier(errandId), today, subjectId, null);
		verify(productWrites, never()).writeQuiz(any());
		verify(submitRecorder, never()).recordQuizTake(any(UUID.class), any(), any(), any(), any(), anyDouble(),
				anyInt(), any());
	}

	@Test
	void createsNewQuizWithQuestionLinkAndRecordsSubmission() {
		when(productSource.quizzes()).thenReturn(List.of());
		when(productWrites.nextQuizId()).thenReturn(quizId);
		when(productWrites.nextQuestionId()).thenReturn(questionId);
		Errand errand = carrier(errandId);

		seeding.seed(errand, today, subjectId, quiz());

		verify(productWrites, times(1)).writeQuestion(eq(quizId), any());

		assertEquals(quizId, errand.getQuizId());
		assertEquals(Boolean.TRUE, errand.getQuizShuffle());

		// The seeded take is one append-only submission record (the doer is the assignee
		// — absent here, so null — occurred on the seeded day).
		verify(submitRecorder).recordQuizTake(errandId, null, quizId, List.of(), Map.of(), 0.5, 2,
				today.minusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant());
	}

	@Test
	void reusesExistingQuizWithoutReseedingQuestions() {
		Quiz existing = new Quiz();
		existing.setId(existingQuizId);
		existing.setTitle("Pool A");
		when(productSource.quizzes()).thenReturn(List.of(existing));
		Errand errand = carrier(errandId);

		seeding.seed(errand, today, subjectId, quiz());

		verify(productWrites, never()).writeQuiz(any());
		verify(productWrites, never()).writeQuestion(any(UUID.class), any());
		assertEquals(existingQuizId, errand.getQuizId());
	}

}

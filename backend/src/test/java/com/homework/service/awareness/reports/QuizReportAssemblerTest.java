package com.homework.service.awareness.reports;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.service.product.ProductSource;
import com.homework.service.quiz.ScoringService;
import com.homework.service.record.RecordStateReader;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link QuizReportAssembler}: the per-question "latest attempt" detail
 * the QUIZ report shows, including the correct-answer line and null-safe handling of
 * options without a score.
 */
class QuizReportAssemblerTest {

	private final UUID errandId = UUID.randomUUID();

	private final UUID questionId = UUID.randomUUID();

	private ProductSource productSource;

	private ScoringService scoringService;

	private QuizReportAssembler assembler;

	private Errand errand;

	@BeforeEach
	void setUp() {
		productSource = mock(ProductSource.class);
		scoringService = mock(ScoringService.class);
		assembler = new QuizReportAssembler(scoringService, productSource, new ObjectMapper());
		errand = new Errand();
		errand.setId(errandId);
		errand.setTitle("Quiz");
	}

	private QuizQuestion question(QuizQuestionType type, String optionsJson) {
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setPrompt("Capital of France?");
		q.setType(type);
		q.setOptions(optionsJson);
		return q;
	}

	private RecordStateReader.Submission submission(String answersJson) {
		return new RecordStateReader.Submission(null, 0.0, 0, answersJson);
	}

	@Test
	void buildDetailScoresEachQuestionAndShowsTheTextKeywords() {
		QuizQuestion q = question(QuizQuestionType.TEXT, "[{\"text\":\"paris\",\"score\":1.0}]");
		when(productSource.questionsByIds(List.of(questionId))).thenReturn(List.of(q));
		when(scoringService.score(eq(q), anyString())).thenReturn(1.0);

		String detail = assembler
			.buildDetail(submission("[{\"questionId\":\"" + questionId + "\",\"answer\":\"Paris\"}]"), errand);

		assertTrue(detail.contains("## \uD83D\uDCDD Latest attempt"));
		assertTrue(detail.contains("**Capital of France?**"));
		assertTrue(detail.contains("Your answer: Paris"));
		assertTrue(detail.contains("Keywords: paris"));
		assertTrue(detail.contains("Score: 100%"));
	}

	@Test
	void buildDetailChoiceCorrectLineIgnoresZeroAndNullScoreOptions() {
		QuizQuestion q = question(QuizQuestionType.CHOICE,
				"[{\"text\":\"right\",\"score\":1.0},{\"text\":\"wrong\",\"score\":0.0},{\"text\":\"nullscore\"}]");
		when(productSource.questionsByIds(List.of(questionId))).thenReturn(List.of(q));
		when(scoringService.score(eq(q), anyString())).thenReturn(0.0);

		String detail = assembler.buildDetail(
				submission("[{\"questionId\":\"" + questionId + "\",\"answer\":\"[\\\"right\\\"]\"}]"), errand);

		assertTrue(detail.contains("Correct: right"));
		assertTrue(detail.contains("Your answer: right"));
		assertTrue(detail.contains("Score: 0%"));
	}

	@Test
	void buildDetailShowsANoAnswersNoteWhenAbsent() {
		String detail = assembler.buildDetail(submission(null), errand);
		assertTrue(detail.contains("_No answers recorded._"));
	}

	@Test
	void buildDetailShowsOrderQuestionsAsSequences() {
		QuizQuestion q = question(QuizQuestionType.ORDER,
				"[{\"text\":\"egg\",\"score\":1.0},{\"text\":\"larva\",\"score\":1.0},{\"text\":\"adult\",\"score\":1.0}]");
		when(productSource.questionsByIds(List.of(questionId))).thenReturn(List.of(q));
		when(scoringService.score(eq(q), anyString())).thenReturn(0.5);

		String detail = assembler.buildDetail(submission(
				"[{\"questionId\":\"" + questionId + "\",\"answer\":\"[\\\"egg\\\",\\\"adult\\\",\\\"larva\\\"]\"}]"),
				errand);

		assertTrue(detail.contains("Correct order: egg \u2192 larva \u2192 adult"));
		assertTrue(detail.contains("Your answer: egg \u2192 adult \u2192 larva"));
		assertTrue(detail.contains("Score: 50%"));
	}

	@Test
	void buildDetailShowsMatchPairsForTheCorrectAnswerAndSubmittedPairs() {
		QuizQuestion q = question(QuizQuestionType.MATCH,
				"[{\"left\":\"a\",\"right\":\"A\"},{\"left\":\"b\",\"right\":\"B\"}]");
		when(productSource.questionsByIds(List.of(questionId))).thenReturn(List.of(q));
		when(scoringService.score(eq(q), anyString())).thenReturn(0.5);

		String detail = assembler.buildDetail(submission("[{\"questionId\":\"" + questionId
				+ "\",\"answer\":\"[[\\\"b\\\",\\\"B\\\"],[\\\"a\\\",\\\"a\\\"]]\"}]"), errand);

		assertTrue(detail.contains("Correct: a \u2192 A, b \u2192 B"));
		assertTrue(detail.contains("Your answer: b \u2192 B, a \u2192 a"));
		// The old TEXT fallback used to print "Keywords: null, null" for MATCH questions.
		assertTrue(!detail.contains("Keywords"));
		assertTrue(detail.contains("Score: 50%"));
	}

	@Test
	void buildDetailShowsSortPairsWithSharedAreas() {
		QuizQuestion q = question(QuizQuestionType.SORT,
				"[{\"left\":\"a\",\"right\":\"A\"},{\"left\":\"aa\",\"right\":\"A\"},{\"left\":\"b\",\"right\":\"B\"},"
						+ "{\"left\":\"bb\",\"right\":\"B\"}]");
		when(productSource.questionsByIds(List.of(questionId))).thenReturn(List.of(q));
		when(scoringService.score(eq(q), anyString())).thenReturn(0.5);

		String detail = assembler.buildDetail(submission("[{\"questionId\":\"" + questionId
				+ "\",\"answer\":\"[[\\\"b\\\",\\\"B\\\"],[\\\"aa\\\",\\\"A\\\"],[\\\"bb\\\",\\\"A\\\"],[\\\"a\\\",\\\"B\\\"]]\"}]"),
				errand);

		assertTrue(detail.contains("Correct: a \u2192 A, aa \u2192 A, b \u2192 B, bb \u2192 B"));
		assertTrue(detail.contains("Your answer: b \u2192 B, aa \u2192 A, bb \u2192 A, a \u2192 B"));
		assertTrue(!detail.contains("Keywords"));
		assertTrue(detail.contains("Score: 50%"));
	}

}

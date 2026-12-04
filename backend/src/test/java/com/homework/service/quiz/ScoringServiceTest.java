package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the type-dispatch contract of {@link ScoringService}: a question is routed to
 * the scorer registered for its type, and a type with no registered scorer scores 0.0 (it
 * is never an error, just no credit).
 */
class ScoringServiceTest {

	private final ChoiceScorer choiceScorer = new ChoiceScorer(new ObjectMapper());

	private final TextScorer textScorer = new TextScorer(new ObjectMapper());

	private final OrderScorer orderScorer = new OrderScorer(new ObjectMapper());

	private QuizQuestion choiceQuestion() {
		QuizQuestion q = new QuizQuestion();
		q.setType(QuizQuestionType.CHOICE);
		q.setOptions("[{\"text\":\"A\",\"score\":1.0},{\"text\":\"B\",\"score\":0.0}]");
		q.setScorerStrategy(ScorerStrategy.ALL_OR_NOTHING);
		return q;
	}

	private QuizQuestion textQuestion() {
		QuizQuestion q = new QuizQuestion();
		q.setType(QuizQuestionType.TEXT);
		q.setOptions("[{\"text\":\"photosynthesis\",\"score\":1.0}]");
		q.setScorerStrategy(ScorerStrategy.PARTIAL_CREDIT);
		return q;
	}

	@Test
	void dispatchesChoiceQuestionsToChoiceScorer() {
		ScoringService service = new ScoringService(List.of(choiceScorer));
		assertEquals(1.0, service.score(choiceQuestion(), "[\"A\"]"));
	}

	@Test
	void dispatchesTextQuestionsToTextScorer() {
		ScoringService service = new ScoringService(List.of(textScorer));
		assertEquals(1.0, service.score(textQuestion(), "Plants do photosynthesis"));
	}

	@Test
	void typeWithNoRegisteredScorerScoresZero() {
		// only CHOICE is registered, so a TEXT question has no scorer and fails.
		ScoringService service = new ScoringService(List.of(choiceScorer));
		assertEquals(0.0, service.score(textQuestion(), "anything"));
	}

	@Test
	void registeredScorersDispatchIndependently() {
		ScoringService service = new ScoringService(List.of(choiceScorer, textScorer));
		assertEquals(1.0, service.score(choiceQuestion(), "[\"A\"]"));
		assertEquals(1.0, service.score(textQuestion(), "It is photosynthesis"));
	}

	@Test
	void dispatchesOrderQuestionsToOrderScorer() {
		ScoringService service = new ScoringService(List.of(choiceScorer, textScorer, orderScorer));
		QuizQuestion q = new QuizQuestion();
		q.setType(QuizQuestionType.ORDER);
		q.setOptions("[{\"text\":\"A\",\"score\":1.0},{\"text\":\"B\",\"score\":1.0}]");
		q.setScorerStrategy(ScorerStrategy.ALL_OR_NOTHING);
		assertEquals(1.0, service.score(q, "[\"A\",\"B\"]"));
	}

}

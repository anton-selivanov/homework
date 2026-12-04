package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Unit tests for the CHOICE scoring rule (multi-select options combined by strategy). */
class ChoiceScorerTest {

	private final ChoiceScorer scorer = new ChoiceScorer(new ObjectMapper());

	private QuizQuestion choice(String optionsJson, ScorerStrategy strategy) {
		QuizQuestion q = new QuizQuestion();
		q.setType(QuizQuestionType.CHOICE);
		q.setOptions(optionsJson);
		q.setScorerStrategy(strategy);
		return q;
	}

	@Test
	void allOrNothingFullMatchScoresOne() {
		assertEquals(1.0, scorer.score(choice("[{\"text\":\"A\",\"score\":0.0},{\"text\":\"B\",\"score\":1.0}]",
				ScorerStrategy.ALL_OR_NOTHING), "[\"B\"]"));
	}

	@Test
	void allOrNothingWrongPickScoresZero() {
		assertEquals(0.0, scorer.score(choice("[{\"text\":\"A\",\"score\":0.0},{\"text\":\"B\",\"score\":1.0}]",
				ScorerStrategy.ALL_OR_NOTHING), "[\"A\"]"));
	}

	@Test
	void allOrNothingExtraPickScoresZero() {
		// matched {A, B, C} is not exactly the fully-correct set {A, B}.
		assertEquals(0.0, scorer.score(
				choice("[{\"text\":\"A\",\"score\":1.0},{\"text\":\"B\",\"score\":1.0},{\"text\":\"C\",\"score\":0.0}]",
						ScorerStrategy.ALL_OR_NOTHING),
				"[\"A\",\"B\",\"C\"]"));
	}

	@Test
	void partialCreditAwardsTheSelectedWeight() {
		assertEquals(0.5, scorer.score(choice("[{\"text\":\"A\",\"score\":0.5},{\"text\":\"B\",\"score\":1.0}]",
				ScorerStrategy.PARTIAL_CREDIT), "[\"A\"]"));
	}

	@Test
	void partialCreditCapsAtOne() {
		assertEquals(1.0, scorer.score(choice("[{\"text\":\"A\",\"score\":0.8},{\"text\":\"B\",\"score\":0.8}]",
				ScorerStrategy.PARTIAL_CREDIT), "[\"A\",\"B\"]"));
	}

	@Test
	void bestPickTakesTheHighestSelectedWeight() {
		assertEquals(1.0, scorer.score(
				choice("[{\"text\":\"A\",\"score\":0.5},{\"text\":\"B\",\"score\":1.0}]", ScorerStrategy.BEST_PICK),
				"[\"A\",\"B\"]"));
	}

	@Test
	void trimsSurroundingWhitespaceOnSelections() {
		assertEquals(1.0,
				scorer.score(choice("[{\"text\":\"B\",\"score\":1.0}]", ScorerStrategy.ALL_OR_NOTHING), "[\" B \"]"));
	}

	@Test
	void bareSingleSelectionStillWorks() {
		// a bare string (not a JSON array) is treated as one selection.
		assertEquals(1.0, scorer.score(choice("[{\"text\":\"B\",\"score\":1.0}]", ScorerStrategy.ALL_OR_NOTHING), "B"));
	}

	@Test
	void blankAnswerScoresZero() {
		assertEquals(0.0, scorer.score(choice("[{\"text\":\"B\",\"score\":1.0}]", ScorerStrategy.PARTIAL_CREDIT), ""));
	}

}

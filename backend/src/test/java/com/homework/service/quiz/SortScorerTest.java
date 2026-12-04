package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for the SORT scoring rule: the stored card→area pairs are the answer key
 * (several cards may share one area), and the submitted placements are scored per card
 * (PARTIAL_CREDIT: 1/N per correctly placed card) or as the exact placement set
 * (ALL_OR_NOTHING) — the same rule as MATCH.
 */
class SortScorerTest {

	private static final double DELTA = 1e-9;

	private final SortScorer scorer = new SortScorer(new ObjectMapper());

	private QuizQuestion sort(String pairsJson, ScorerStrategy strategy) {
		QuizQuestion q = new QuizQuestion();
		q.setType(QuizQuestionType.SORT);
		q.setOptions(pairsJson);
		q.setScorerStrategy(strategy);
		return q;
	}

	/** cat + dog → mammals, koi → fish (two cards share the "mammals" area). */
	private QuizQuestion key(ScorerStrategy strategy) {
		return sort("[{\"left\":\"cat\",\"right\":\"mammals\"},{\"left\":\"dog\",\"right\":\"mammals\"},"
				+ "{\"left\":\"koi\",\"right\":\"fish\"}]", strategy);
	}

	private static final String ALL = "[[\"cat\",\"mammals\"],[\"dog\",\"mammals\"],[\"koi\",\"fish\"]]";

	@Test
	void exactPlacementsScoreOneForBothStrategies() {
		assertEquals(1.0, scorer.score(key(ScorerStrategy.PARTIAL_CREDIT), ALL), DELTA);
		assertEquals(1.0, scorer.score(key(ScorerStrategy.ALL_OR_NOTHING), ALL), DELTA);
	}

	@Test
	void partialCreditIsOnePerCorrectlyPlacedCard() {
		assertEquals(1.0 / 3.0, scorer.score(key(ScorerStrategy.PARTIAL_CREDIT),
				"[[\"cat\",\"fish\"],[\"dog\",\"mammals\"],[\"koi\",\"mammals\"]]"), DELTA);
		assertEquals(2.0 / 3.0, scorer.score(key(ScorerStrategy.PARTIAL_CREDIT),
				"[[\"cat\",\"mammals\"],[\"dog\",\"mammals\"],[\"koi\",\"mammals\"]]"), DELTA);
	}

	@Test
	void anUnplacedCardEarnsNoCredit() {
		// Only two of the three cards placed, both correctly: 2/3.
		assertEquals(0.0,
				scorer.score(key(ScorerStrategy.ALL_OR_NOTHING), "[[\"cat\",\"mammals\"],[\"dog\",\"mammals\"]]"),
				DELTA);
		assertEquals(2.0 / 3.0,
				scorer.score(key(ScorerStrategy.PARTIAL_CREDIT), "[[\"cat\",\"mammals\"],[\"dog\",\"mammals\"]]"),
				DELTA);
	}

	@Test
	void theOrderInWhichTheStudentPlacesCardsDoesNotMatter() {
		assertEquals(1.0, scorer.score(key(ScorerStrategy.ALL_OR_NOTHING),
				"[[\"koi\",\"fish\"],[\"dog\",\"mammals\"],[\"cat\",\"mammals\"]]"), DELTA);
	}

	@Test
	void placementsAreTrimmedAndCaseSensitive() {
		assertEquals(1.0, scorer.score(key(ScorerStrategy.ALL_OR_NOTHING),
				"[[\" cat \",\"mammals\"],[\"dog\",\" mammals\"],[\"koi\",\"fish\"]]"), DELTA);
		assertEquals(0.0, scorer.score(key(ScorerStrategy.ALL_OR_NOTHING),
				"[[\"Cat\",\"mammals\"],[\"dog\",\"mammals\"],[\"koi\",\"fish\"]]"), DELTA);
	}

	@Test
	void placingACardInTheWrongAreaEarnsNothing() {
		assertEquals(0.0, scorer.score(key(ScorerStrategy.PARTIAL_CREDIT), "[[\"cat\",\"fish\"]]"), DELTA);
	}

	@Test
	void bestPickHasNoMeaningForSorting() {
		assertEquals(0.0, scorer.score(key(ScorerStrategy.BEST_PICK), ALL), DELTA);
	}

	@Test
	void blankAnswerScoresZero() {
		assertEquals(0.0, scorer.score(key(ScorerStrategy.PARTIAL_CREDIT), ""), DELTA);
		assertEquals(0.0, scorer.score(key(ScorerStrategy.ALL_OR_NOTHING), "not json"), DELTA);
	}

}

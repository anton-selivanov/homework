package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for the ORDER scoring rule: the stored options array (in order) is the
 * answer key, and the submitted sequence is scored by positions + transitions
 * (PARTIAL_CREDIT) or exact-match (ALL_OR_NOTHING).
 */
class OrderScorerTest {

	private static final double DELTA = 1e-9;

	private final OrderScorer scorer = new OrderScorer(new ObjectMapper());

	private QuizQuestion order(String optionsJson, ScorerStrategy strategy) {
		QuizQuestion q = new QuizQuestion();
		q.setType(QuizQuestionType.ORDER);
		q.setOptions(optionsJson);
		q.setScorerStrategy(strategy);
		return q;
	}

	private QuizQuestion abcd(ScorerStrategy strategy) {
		return order("[{\"text\":\"A\",\"score\":1.0},{\"text\":\"B\",\"score\":1.0},"
				+ "{\"text\":\"C\",\"score\":1.0},{\"text\":\"D\",\"score\":1.0}]", strategy);
	}

	@Test
	void exactOrderScoresOneForBothStrategies() {
		assertEquals(1.0, scorer.score(abcd(ScorerStrategy.PARTIAL_CREDIT), "[\"A\",\"B\",\"C\",\"D\"]"), DELTA);
		assertEquals(1.0, scorer.score(abcd(ScorerStrategy.ALL_OR_NOTHING), "[\"A\",\"B\",\"C\",\"D\"]"), DELTA);
	}

	@Test
	void wrongOrderAllOrNothingScoresZero() {
		assertEquals(0.0, scorer.score(abcd(ScorerStrategy.ALL_OR_NOTHING), "[\"B\",\"A\",\"C\",\"D\"]"), DELTA);
	}

	@Test
	void partialCreditCountsCorrectPositionsAndTransitions() {
		// B,A,C,D: positions C and D are correct (2), transition C->D is correct (1);
		// 4 items + 3 transitions = 7 units, so the score is 3/7.
		assertEquals(3.0 / 7.0, scorer.score(abcd(ScorerStrategy.PARTIAL_CREDIT), "[\"B\",\"A\",\"C\",\"D\"]"), DELTA);
	}

	@Test
	void partialCreditCountsTransitionsAnywhereInTheStudentSequence() {
		// C,D,A,B: no correct position, but the adjacent pairs C->D and A->B both occur
		// in the correct order -> 2 transitions / 7 units.
		assertEquals(2.0 / 7.0, scorer.score(abcd(ScorerStrategy.PARTIAL_CREDIT), "[\"C\",\"D\",\"A\",\"B\"]"), DELTA);
	}

	@Test
	void fullyReversedSequenceScoresZero() {
		// D,C,B,A: no correct position and none of DC/CB/BA is a correct adjacent pair.
		assertEquals(0.0, scorer.score(abcd(ScorerStrategy.PARTIAL_CREDIT), "[\"D\",\"C\",\"B\",\"A\"]"), DELTA);
	}

	@Test
	void partialCreditStillAwardsWithAShorterSequence() {
		// B,C,D: no correct position, transitions B->C and C->D are correct -> 2/7.
		assertEquals(2.0 / 7.0, scorer.score(abcd(ScorerStrategy.PARTIAL_CREDIT), "[\"B\",\"C\",\"D\"]"), DELTA);
	}

	@Test
	void duplicateLabelsCannotClaimTheSameTransitionTwice() {
		// A,A,B: positions A (1), transitions A->B (1); 3 items + 2 transitions = 5
		// units.
		QuizQuestion q = order(
				"[{\"text\":\"A\",\"score\":1.0},{\"text\":\"A\",\"score\":1.0}," + "{\"text\":\"B\",\"score\":1.0}]",
				ScorerStrategy.PARTIAL_CREDIT);
		assertEquals(2.0 / 5.0, scorer.score(q, "[\"A\",\"B\",\"A\"]"), DELTA);
	}

	@Test
	void matchingIsTrimmedAndCaseSensitive() {
		assertEquals(1.0, scorer.score(abcd(ScorerStrategy.ALL_OR_NOTHING), "[\" A\",\"B \",\"C\",\"D\"]"), DELTA);
		assertEquals(0.0, scorer.score(abcd(ScorerStrategy.ALL_OR_NOTHING), "[\"a\",\"b\",\"c\",\"d\"]"), DELTA);
	}

	@Test
	void bestPickHasNoMeaningForOrdering() {
		assertEquals(0.0, scorer.score(abcd(ScorerStrategy.BEST_PICK), "[\"A\",\"B\",\"C\",\"D\"]"), DELTA);
	}

	@Test
	void blankAnswerScoresZero() {
		assertEquals(0.0, scorer.score(abcd(ScorerStrategy.PARTIAL_CREDIT), ""), DELTA);
	}

}

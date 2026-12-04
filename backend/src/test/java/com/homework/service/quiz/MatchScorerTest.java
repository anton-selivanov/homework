package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for the MATCH scoring rule: the stored match pairs are the answer key, and
 * the submitted pairs are scored per pair (PARTIAL_CREDIT: 1/N per correct pair) or as
 * the exact pair set (ALL_OR_NOTHING).
 */
class MatchScorerTest {

	private static final double DELTA = 1e-9;

	private final MatchScorer scorer = new MatchScorer(new ObjectMapper());

	private QuizQuestion match(String pairsJson, ScorerStrategy strategy) {
		QuizQuestion q = new QuizQuestion();
		q.setType(QuizQuestionType.MATCH);
		q.setOptions(pairsJson);
		q.setScorerStrategy(strategy);
		return q;
	}

	private QuizQuestion pairs(ScorerStrategy strategy) {
		return match("[{\"left\":\"A1\",\"right\":\"B1\"},{\"left\":\"A2\",\"right\":\"B2\"},"
				+ "{\"left\":\"A3\",\"right\":\"B3\"},{\"left\":\"A4\",\"right\":\"B4\"}]", strategy);
	}

	private static final String ALL = "[[\"A1\",\"B1\"],[\"A2\",\"B2\"],[\"A3\",\"B3\"],[\"A4\",\"B4\"]]";

	@Test
	void exactPairsScoreOneForBothStrategies() {
		assertEquals(1.0, scorer.score(pairs(ScorerStrategy.PARTIAL_CREDIT), ALL), DELTA);
		assertEquals(1.0, scorer.score(pairs(ScorerStrategy.ALL_OR_NOTHING), ALL), DELTA);
	}

	@Test
	void partialCreditIsOnePairPerCorrectMatch() {
		assertEquals(1.0 / 4.0, scorer.score(pairs(ScorerStrategy.PARTIAL_CREDIT),
				"[[\"A1\",\"B1\"],[\"A2\",\"B3\"],[\"A3\",\"B4\"],[\"A4\",\"B2\"]]"), DELTA);
		assertEquals(2.0 / 4.0, scorer.score(pairs(ScorerStrategy.PARTIAL_CREDIT),
				"[[\"A1\",\"B1\"],[\"A2\",\"B2\"],[\"A3\",\"B4\"],[\"A4\",\"B3\"]]"), DELTA);
	}

	@Test
	void incompleteSubmissionScoresPartially() {
		// Only two of the four pairs present: 2/4, even though both are correct.
		assertEquals(0.5, scorer.score(pairs(ScorerStrategy.PARTIAL_CREDIT), "[[\"A1\",\"B1\"],[\"A2\",\"B2\"]]"),
				DELTA);
	}

	@Test
	void wrongPairsAllOrNothingScoresZero() {
		assertEquals(0.0, scorer.score(pairs(ScorerStrategy.ALL_OR_NOTHING),
				"[[\"A1\",\"B2\"],[\"A2\",\"B1\"],[\"A3\",\"B3\"],[\"A4\",\"B4\"]]"), DELTA);
		assertEquals(0.0,
				scorer.score(pairs(ScorerStrategy.ALL_OR_NOTHING), "[[\"A1\",\"B1\"],[\"A2\",\"B2\"],[\"A3\",\"B3\"]]"),
				DELTA);
	}

	@Test
	void theOrderInWhichTheStudentMakesPairsDoesNotMatter() {
		assertEquals(1.0, scorer.score(pairs(ScorerStrategy.PARTIAL_CREDIT),
				"[[\"A4\",\"B4\"],[\"A1\",\"B1\"],[\"A3\",\"B3\"],[\"A2\",\"B2\"]]"), DELTA);
	}

	@Test
	void matchingIsTrimmedAndCaseSensitive() {
		assertEquals(1.0, scorer.score(pairs(ScorerStrategy.ALL_OR_NOTHING),
				"[[\" A1\",\"B1 \"],[\"A2\",\"B2\"],[\"A3\",\"B3\"],[\"A4\",\"B4\"]]"), DELTA);
		assertEquals(0.0, scorer.score(pairs(ScorerStrategy.ALL_OR_NOTHING),
				"[[\"a1\",\"B1\"],[\"A2\",\"B2\"],[\"A3\",\"B3\"],[\"A4\",\"B4\"]]"), DELTA);
	}

	@Test
	void aPairAgainstTheWrongSideEarnsNothing() {
		// A1 connected to B2: not one of the stored pairs -> 0.0.
		assertEquals(0.0, scorer.score(pairs(ScorerStrategy.PARTIAL_CREDIT), "[[\"A1\",\"B2\"]]"), DELTA);
	}

	@Test
	void duplicatePairsCannotClaimMoreCreditThanStored() {
		// Stored key has the A1->B1 pair twice (plus A2->B2): 3 pairs total. Submitting
		// A1->B1 twice is worth at most the two stored occurrences -> 2/3.
		QuizQuestion q = match("[{\"left\":\"A1\",\"right\":\"B1\"},{\"left\":\"A1\",\"right\":\"B1\"},"
				+ "{\"left\":\"A2\",\"right\":\"B2\"}]", ScorerStrategy.PARTIAL_CREDIT);
		assertEquals(2.0 / 3.0, scorer.score(q, "[[\"A1\",\"B1\"],[\"A1\",\"B1\"]]"), DELTA);
		assertEquals(1.0 / 3.0, scorer.score(q, "[[\"A1\",\"B1\"]]"), DELTA);
	}

	@Test
	void bestPickHasNoMeaningForMatching() {
		assertEquals(0.0, scorer.score(pairs(ScorerStrategy.BEST_PICK), ALL), DELTA);
	}

	@Test
	void blankAnswerScoresZero() {
		assertEquals(0.0, scorer.score(pairs(ScorerStrategy.PARTIAL_CREDIT), ""), DELTA);
		assertEquals(0.0, scorer.score(pairs(ScorerStrategy.ALL_OR_NOTHING), "not json"), DELTA);
	}

}

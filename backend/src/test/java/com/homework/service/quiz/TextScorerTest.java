package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Unit tests for the TEXT scoring rule (matched keywords combined by strategy). */
class TextScorerTest {

	private final TextScorer scorer = new TextScorer(new ObjectMapper());

	private QuizQuestion text(String keywordsJson, ScorerStrategy strategy) {
		QuizQuestion q = new QuizQuestion();
		q.setType(QuizQuestionType.TEXT);
		q.setOptions(keywordsJson);
		q.setScorerStrategy(strategy);
		return q;
	}

	@Test
	void partialCreditAwardsFoundKeywordWeight() {
		assertEquals(0.5,
				scorer.score(text("[{\"text\":\"photosynthesis\",\"score\":1.0},{\"text\":\"sunlight\",\"score\":0.5}]",
						ScorerStrategy.PARTIAL_CREDIT), "It needs sunlight and water"));
	}

	@Test
	void partialCreditSumsMultipleKeywords() {
		assertEquals(1.0,
				scorer.score(text("[{\"text\":\"water\",\"score\":0.5},{\"text\":\"sunlight\",\"score\":0.5}]",
						ScorerStrategy.PARTIAL_CREDIT), "Plants use water and sunlight to make sugar"));
	}

	@Test
	void bestPickTakesTheHighestFoundKeyword() {
		assertEquals(0.5,
				scorer.score(text("[{\"text\":\"water\",\"score\":0.5},{\"text\":\"sunlight\",\"score\":0.5}]",
						ScorerStrategy.BEST_PICK), "Just water"));
	}

	@Test
	void allOrNothingRequiresExactlyTheFullyCorrectSet() {
		assertEquals(1.0, scorer.score(text("[{\"text\":\"co2\",\"score\":1.0},{\"text\":\"hint\",\"score\":0.0}]",
				ScorerStrategy.ALL_OR_NOTHING), "CO2 is absorbed"));
	}

	@Test
	void allOrNothingFailsWhenOnlyPartialKeywordFound() {
		assertEquals(0.0, scorer.score(text("[{\"text\":\"co2\",\"score\":1.0},{\"text\":\"hint\",\"score\":0.5}]",
				ScorerStrategy.ALL_OR_NOTHING), "It mentions a hint only"));
	}

	@Test
	void noKeywordFoundScoresZero() {
		assertEquals(0.0,
				scorer.score(text("[{\"text\":\"carbon dioxide\",\"score\":1.0}]", ScorerStrategy.PARTIAL_CREDIT),
						"something else entirely"));
	}

	@Test
	void blankAnswerScoresZero() {
		assertEquals(0.0,
				scorer.score(text("[{\"text\":\"water\",\"score\":1.0}]", ScorerStrategy.PARTIAL_CREDIT), "   "));
	}

	@Test
	void questionWithNoKeywordsScoresZero() {
		assertEquals(0.0, scorer.score(text("[]", ScorerStrategy.PARTIAL_CREDIT), "anything at all"));
	}

}

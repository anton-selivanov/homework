package com.homework.service.quiz;

import com.homework.dto.quiz.QuestionOption;
import com.homework.carrier.ScorerStrategy;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Unit tests for the pool-level score aggregation strategies. */
class AggregatorTest {

	private QuestionOption option(String text, double score) {
		return new QuestionOption(text, BigDecimal.valueOf(score));
	}

	@Test
	void partialCreditSumsSelectedWeights() {
		List<QuestionOption> items = List.of(option("A", 0.3), option("B", 0.4));
		assertEquals(0.7, Aggregator.score(ScorerStrategy.PARTIAL_CREDIT, items, items), 1e-9);
	}

	@Test
	void partialCreditCapsAtOne() {
		List<QuestionOption> items = List.of(option("A", 0.6), option("B", 0.6));
		assertEquals(1.0, Aggregator.score(ScorerStrategy.PARTIAL_CREDIT, items, items), 1e-9);
	}

	@Test
	void partialCreditEmptyIsZero() {
		assertEquals(0.0, Aggregator.score(ScorerStrategy.PARTIAL_CREDIT, List.of(option("A", 0.3)), List.of()), 1e-9);
	}

	@Test
	void bestPickTakesHighestWeight() {
		List<QuestionOption> items = List.of(option("A", 0.3), option("B", 0.9));
		assertEquals(0.9, Aggregator.score(ScorerStrategy.BEST_PICK, items, items), 1e-9);
	}

	@Test
	void bestPickEmptyIsZero() {
		assertEquals(0.0, Aggregator.score(ScorerStrategy.BEST_PICK, List.of(option("A", 0.3)), List.of()), 1e-9);
	}

	@Test
	void allOrNothingFullWhenEveryPickIsFullWeight() {
		List<QuestionOption> items = List.of(option("A", 1.0), option("B", 1.0));
		assertEquals(1.0, Aggregator.score(ScorerStrategy.ALL_OR_NOTHING, items, items), 1e-9);
	}

	@Test
	void allOrNothingZeroWhenAnyPickIsPartial() {
		List<QuestionOption> items = List.of(option("A", 1.0), option("B", 0.5));
		List<QuestionOption> matched = List.of(option("A", 1.0), option("B", 0.5));
		assertEquals(0.0, Aggregator.score(ScorerStrategy.ALL_OR_NOTHING, items, matched), 1e-9);
	}

	@Test
	void allOrNothingZeroWhenMissingARequiredPick() {
		List<QuestionOption> items = List.of(option("A", 1.0), option("B", 1.0));
		List<QuestionOption> matched = List.of(option("A", 1.0));
		assertEquals(0.0, Aggregator.score(ScorerStrategy.ALL_OR_NOTHING, items, matched), 1e-9);
	}

	@Test
	void allOrNothingZeroWhenEmpty() {
		assertEquals(0.0, Aggregator.score(ScorerStrategy.ALL_OR_NOTHING, List.of(option("A", 1.0)), List.of()), 1e-9);
	}

}

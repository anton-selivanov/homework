package com.homework.service.quiz;

import com.homework.dto.quiz.QuestionOption;
import com.homework.carrier.ScorerStrategy;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Combines a question's matched items into a single 0.0–1.0 score, per the question's
 * {@link ScorerStrategy}. This is the single place that implements the three strategies
 * so both CHOICE and TEXT scoring share identical semantics — they only differ in HOW
 * they determine which items matched.
 */
final class Aggregator {

	private Aggregator() {
	}

	/**
	 * Compute the question score.
	 * @param strategy the question's scoring strategy
	 * @param items the question's full scored items (used by ALL_OR_NOTHING to know which
	 * items are the fully-correct target set)
	 * @param matched the subset the student actually matched (selected / found)
	 */
	static double score(ScorerStrategy strategy, List<QuestionOption> items, List<QuestionOption> matched) {
		if (matched == null || matched.isEmpty()) {
			return 0.0;
		}
		return switch (strategy) {
			case PARTIAL_CREDIT -> Math.min(1.0, matched.stream().mapToDouble(Aggregator::itemScore).sum());
			case BEST_PICK -> matched.stream().mapToDouble(Aggregator::itemScore).max().orElse(0.0);
			case ALL_OR_NOTHING -> allOrNothing(items, matched) ? 1.0 : 0.0;
		};
	}

	private static double itemScore(QuestionOption option) {
		return option.score() != null ? option.score().doubleValue() : 0.0;
	}

	/**
	 * Full marks only when the matched set is EXACTLY the set of fully-correct (score
	 * 1.0) items — all of them, and nothing else.
	 */
	private static boolean allOrNothing(List<QuestionOption> items, List<QuestionOption> matched) {
		Set<String> target = items.stream()
			.filter(o -> itemScore(o) >= 1.0)
			.map(o -> o.text().trim().toLowerCase())
			.collect(Collectors.toSet());
		Set<String> got = matched.stream().map(o -> o.text().trim().toLowerCase()).collect(Collectors.toSet());
		return target.equals(got);
	}

}

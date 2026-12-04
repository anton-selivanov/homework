package com.homework.service.quiz;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.quiz.MatchPair;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Scorer for {@code MATCH} questions (connect each item of one set to its partner in
 * another set). The answer key is the question's stored match pairs — a JSON array of
 * {@code {left, right}} objects in the {@code options} column; the student's answer is a
 * JSON array of the pairs they made, each a two-element array of {@code [left, right]}
 * texts.
 *
 * <p>
 * Per the question's {@link ScorerStrategy}:
 * <ul>
 * <li>{@code PARTIAL_CREDIT} — every correct pair earns 1/N of the question, so the score
 * is {@code correctPairs / N} (capped at 1.0).</li>
 * <li>{@code ALL_OR_NOTHING} — full marks (1.0) only when the submitted pairs are exactly
 * the stored set; otherwise 0.0.</li>
 * </ul>
 *
 * <p>
 * {@code BEST_PICK} has no meaning for matching (it is rejected at validation) and scores
 * 0.0 here. Matching is a trimmed, case-sensitive exact match and is multiset-safe, so
 * duplicate pairs are handled correctly.
 */
@Component
public class MatchScorer implements QuestionScorer {

	/** Joins a pair's two sides into a unique key (NUL never occurs in item text). */
	private static final String SEPARATOR = "\u0000";

	/**
	 * Shape of a submitted answer: a JSON array of two-element [left, right] text pairs.
	 */
	private static final TypeReference<List<List<String>>> ANSWER_SHAPE = new TypeReference<>() {
	};

	private final ObjectMapper objectMapper;

	public MatchScorer(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	@Override
	public QuizQuestionType type() {
		return QuizQuestionType.MATCH;
	}

	@Override
	public double score(QuizQuestion question, String answer) {
		List<MatchPair> stored = QuestionOptions.parsePairs(question.getOptions(), objectMapper)
			.stream()
			.map(pair -> new MatchPair(pair.left().trim(), pair.right().trim()))
			.filter(pair -> !pair.left().isEmpty() && !pair.right().isEmpty())
			.toList();
		if (stored.isEmpty()) {
			return 0.0;
		}
		List<MatchPair> submitted = submittedPairs(answer).stream()
			.map(pair -> new MatchPair(pair.left().trim(), pair.right().trim()))
			.filter(pair -> !pair.left().isEmpty() && !pair.right().isEmpty())
			.toList();
		if (submitted.isEmpty()) {
			return 0.0;
		}

		ScorerStrategy strategy = QuestionOptions.strategy(question);
		if (strategy == ScorerStrategy.ALL_OR_NOTHING) {
			return samePairs(submitted, stored) ? 1.0 : 0.0;
		}
		if (strategy == ScorerStrategy.PARTIAL_CREDIT) {
			return Math.min(1.0, countCorrectPairs(submitted, stored) / (double) stored.size());
		}
		// BEST_PICK has no meaning for matching (rejected at question validation).
		return 0.0;
	}

	/**
	 * The number of stored pairs the student matched, counting each pair at most as often
	 * as it occurs in the stored key, so a duplicate pair cannot claim more credit than
	 * it is worth (multiset-safe).
	 */
	private long countCorrectPairs(List<MatchPair> submitted, List<MatchPair> stored) {
		Map<String, Long> available = pairCounts(stored);
		long matched = 0;
		for (Map.Entry<String, Long> pair : pairCounts(submitted).entrySet()) {
			long want = Math.min(pair.getValue(), available.getOrDefault(pair.getKey(), 0L));
			if (want > 0) {
				available.put(pair.getKey(), available.get(pair.getKey()) - want);
				matched += want;
			}
		}
		return matched;
	}

	/** Multiset equality on the pair keys — the exact stored set, nothing else. */
	private boolean samePairs(List<MatchPair> submitted, List<MatchPair> stored) {
		return pairCounts(submitted).equals(pairCounts(stored));
	}

	/**
	 * The multiset of pair keys (the two sides joined by the {@link #SEPARATOR}), in
	 * first-seen order.
	 */
	private Map<String, Long> pairCounts(List<MatchPair> pairs) {
		Map<String, Long> counts = new LinkedHashMap<>();
		for (MatchPair pair : pairs) {
			counts.merge(pair.left() + SEPARATOR + pair.right(), 1L, Long::sum);
		}
		return counts;
	}

	/**
	 * The student's answer is a JSON array of the pairs they made:
	 * {@code [["left", "right"], ...]}. Entries that are not two-sided text pairs are
	 * ignored.
	 */
	private List<MatchPair> submittedPairs(String answer) {
		if (answer == null || answer.isBlank()) {
			return List.of();
		}
		try {
			List<List<String>> raw = objectMapper.readValue(answer, ANSWER_SHAPE);
			if (raw == null) {
				return List.of();
			}
			List<MatchPair> pairs = new ArrayList<>();
			for (List<String> entry : raw) {
				if (entry != null && entry.size() >= 2 && entry.get(0) != null && entry.get(1) != null) {
					pairs.add(new MatchPair(entry.get(0), entry.get(1)));
				}
			}
			return pairs;
		}
		catch (JsonProcessingException e) {
			return List.of();
		}
	}

}

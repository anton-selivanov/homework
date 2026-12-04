package com.homework.service.quiz;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Scorer for {@code ORDER} questions (put the items in the correct order). The question's
 * {@code options} array, in its stored order, IS the answer key; the student's answer is
 * a JSON array of the item texts in their chosen sequence.
 *
 * <p>
 * Per the question's {@link ScorerStrategy}:
 * <ul>
 * <li>{@code PARTIAL_CREDIT} — every unit of the correct sequence earns part of the
 * score: one unit per item (a "position") and one unit per gap between items (a
 * "transition"), i.e. {@code n + (n-1) = 2n-1} units total. A correct POSITION is the
 * student's i-th item matching the i-th item of the correct sequence; a correct
 * TRANSITION is an adjacent pair in the student's sequence that also occurs adjacent (in
 * the same order) somewhere in the correct sequence. Score =
 * {@code (correctPositions + correctTransitions) / (2n-1)}.</li>
 * <li>{@code ALL_OR_NOTHING} — full marks (1.0) only when the submitted sequence exactly
 * equals the correct sequence; otherwise 0.0.</li>
 * </ul>
 *
 * <p>
 * {@code BEST_PICK} has no meaning for ordering (it is rejected at validation) and scores
 * 0.0 here. Matching is a trimmed, case-sensitive exact text match and is multiset-safe,
 * so duplicate labels are handled correctly.
 */
@Component
public class OrderScorer implements QuestionScorer {

	private final ObjectMapper objectMapper;

	public OrderScorer(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	@Override
	public QuizQuestionType type() {
		return QuizQuestionType.ORDER;
	}

	@Override
	public double score(QuizQuestion question, String answer) {
		List<String> target = QuestionOptions.parse(question.getOptions(), objectMapper)
			.stream()
			.map(option -> option.text().trim())
			.filter(text -> !text.isEmpty())
			.toList();
		if (target.isEmpty()) {
			return 0.0;
		}
		List<String> submitted = submittedSequence(answer).stream()
			.map(String::trim)
			.filter(text -> !text.isEmpty())
			.toList();
		if (submitted.isEmpty()) {
			return 0.0;
		}

		ScorerStrategy strategy = QuestionOptions.strategy(question);
		if (strategy == ScorerStrategy.ALL_OR_NOTHING) {
			return sameSequence(submitted, target) ? 1.0 : 0.0;
		}
		if (strategy == ScorerStrategy.PARTIAL_CREDIT) {
			int n = target.size();
			long correctPositions = 0;
			for (int i = 0; i < Math.min(submitted.size(), target.size()); i++) {
				if (submitted.get(i).equals(target.get(i))) {
					correctPositions++;
				}
			}
			long units = 2L * n - 1L;
			return (correctPositions + countCorrectTransitions(submitted, target)) / (double) units;
		}
		// BEST_PICK has no meaning for an ordering (rejected at question validation).
		return 0.0;
	}

	/**
	 * The number of adjacent pairs in the student's sequence that also occur adjacent (in
	 * the same order) in the correct sequence. Each adjacent pair in the correct sequence
	 * is matched at most once, so duplicate labels cannot claim the same pair twice
	 * (multiset matching on the sequences' adjacent pairs).
	 */
	private long countCorrectTransitions(List<String> submitted, List<String> target) {
		Map<String, Long> available = adjacentPairs(target);
		long matched = 0;
		for (Map.Entry<String, Long> pair : adjacentPairs(submitted).entrySet()) {
			long want = Math.min(pair.getValue(), available.getOrDefault(pair.getKey(), 0L));
			if (want > 0) {
				available.put(pair.getKey(), available.get(pair.getKey()) - want);
				matched += want;
			}
		}
		return matched;
	}

	/** The multiset of adjacent pairs of a sequence ("a>b" keys), in first-seen order. */
	private Map<String, Long> adjacentPairs(List<String> sequence) {
		Map<String, Long> pairs = new LinkedHashMap<>();
		for (int i = 0; i + 1 < sequence.size(); i++) {
			String key = sequence.get(i) + "\u0000" + sequence.get(i + 1);
			pairs.merge(key, 1L, Long::sum);
		}
		return pairs;
	}

	private boolean sameSequence(List<String> submitted, List<String> target) {
		if (submitted.size() != target.size()) {
			return false;
		}
		for (int i = 0; i < target.size(); i++) {
			if (!submitted.get(i).equals(target.get(i))) {
				return false;
			}
		}
		return true;
	}

	/** The student's answer is a JSON array of the item texts, in their chosen order. */
	private List<String> submittedSequence(String answer) {
		if (answer == null || answer.isBlank()) {
			return List.of();
		}
		try {
			List<String> sequence = objectMapper.readValue(answer, new TypeReference<List<String>>() {
			});
			return sequence == null ? List.of() : new ArrayList<>(sequence);
		}
		catch (JsonProcessingException e) {
			return List.of();
		}
	}

}

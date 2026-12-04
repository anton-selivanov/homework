package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.QuizQuestionType;
import org.springframework.stereotype.Component;

/**
 * Scorer for {@code SORT} questions (place each card into its correct area — one area can
 * hold several cards). The answer key is the question's stored card→area pairs — a JSON
 * array of {@code {left, right}} objects (card, area) in the {@code options} column; the
 * student's answer is a JSON array of the placements they made, each a two-element array
 * of {@code [card, area]} texts.
 *
 * <p>
 * The scoring rule is exactly the MATCH one — the key is a set of card→right-side pairs,
 * so it is shared by inheriting from {@link MatchScorer}: {@code PARTIAL_CREDIT} gives
 * every correctly placed card 1/N of the question (capped at 1.0), and
 * {@code ALL_OR_NOTHING} gives full marks only when the submitted placements are exactly
 * the stored set. {@code BEST_PICK} has no meaning here (rejected at validation) and
 * scores 0.0.
 */
@Component
public class SortScorer extends MatchScorer {

	public SortScorer(ObjectMapper objectMapper) {
		super(objectMapper);
	}

	@Override
	public QuizQuestionType type() {
		return QuizQuestionType.SORT;
	}

}

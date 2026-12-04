package com.homework.productkinds;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;

import java.util.List;

/**
 * The governed {@code specs} for the {@code question} kind (see
 * {@code docs/DATA_MODEL.md} §4.2). Follows the current question shape so the
 * source→product backfill stays a lossless copy: {@code type} selects the answer-key
 * semantics, {@code options} holds the scored items ({@code {text, score}}, 0.0–1.0
 * weights), and {@code scorer} decides how the matched items combine. {@code weight} is a
 * forward-compatible optional multiplier (not yet stored per question).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record QuestionSpec(QuizQuestionType type, List<QuestionItem> options, ScorerStrategy scorer, Double weight) {

	public QuestionSpec {
		options = options == null ? List.of() : List.copyOf(options);
	}

	/** One scored item: a label plus its 0.0–1.0 partial-credit weight. */
	@JsonInclude(JsonInclude.Include.NON_NULL)
	public record QuestionItem(String text, double score) {
	}

	/**
	 * The default question spec: an empty CHOICE question with partial-credit scoring.
	 */
	public static QuestionSpec defaults() {
		return new QuestionSpec(QuizQuestionType.CHOICE, List.of(), ScorerStrategy.PARTIAL_CREDIT, null);
	}

}

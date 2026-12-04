package com.homework.dto.quiz;

import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Partial update for a question: omitted fields are left unchanged. {@code options} is
 * the full list of scored items (replaced wholesale when present) for TEXT/CHOICE/ORDER,
 * {@code matchPairs} the full list of correct pairs (replaced wholesale when present) for
 * MATCH; {@code scorerStrategy} defaults to {@code PARTIAL_CREDIT} when omitted on
 * create.
 */
public record QuestionUpdateRequest(@Size(max = 5000, message = "Prompt must not exceed 5000 characters") String prompt,

		QuizQuestionType type,

		@Valid List<QuestionOption> options,

		@Valid List<MatchPair> matchPairs,

		ScorerStrategy scorerStrategy) {
}

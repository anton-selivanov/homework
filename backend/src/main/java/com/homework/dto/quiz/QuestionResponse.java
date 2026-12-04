package com.homework.dto.quiz;

import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;

import java.util.List;
import java.util.UUID;

/**
 * A quiz question from a quiz (question bank). {@code options} are the scored items — the
 * answer choices for CHOICE, the scored keywords for TEXT — and {@code scorerStrategy} is
 * how they combine into a 0.0–1.0 score.
 */
public record QuestionResponse(UUID id, UUID quizId, String prompt, QuizQuestionType type, List<QuestionOption> options,
		List<MatchPair> matchPairs, ScorerStrategy scorerStrategy) {
}

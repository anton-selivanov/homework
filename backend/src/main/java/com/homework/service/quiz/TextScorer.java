package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.quiz.QuestionOption;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Scorer for {@code TEXT} questions. The student writes free text; the keywords that
 * appear in the answer (case-insensitive substring) are collected and their scores are
 * combined by the question's strategy (via {@link Aggregator}).
 *
 * <p>
 * There is no "non-blank answer = correct" fallback: a keyword must actually appear to
 * earn credit, and a question with no keywords scores 0.0.
 */
@Component
public class TextScorer implements QuestionScorer {

	private final ObjectMapper objectMapper;

	public TextScorer(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	@Override
	public QuizQuestionType type() {
		return QuizQuestionType.TEXT;
	}

	@Override
	public double score(QuizQuestion question, String answer) {
		List<QuestionOption> keywords = QuestionOptions.parse(question.getOptions(), objectMapper);
		if (keywords.isEmpty() || answer == null || answer.isBlank()) {
			return 0.0;
		}
		String haystack = answer.toLowerCase();
		List<QuestionOption> matched = keywords.stream().filter(keyword -> {
			String text = keyword.text().trim().toLowerCase();
			return !text.isEmpty() && haystack.contains(text);
		}).toList();
		return Aggregator.score(QuestionOptions.strategy(question), keywords, matched);
	}

}

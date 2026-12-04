package com.homework.service.quiz;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.quiz.QuestionOption;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Scorer for {@code CHOICE} questions (multi-select). The student's answer is a JSON
 * array of the option texts they selected; the options they matched are collected and
 * their scores are combined by the question's {@link com.homework.carrier.ScorerStrategy}
 * (via {@link Aggregator}).
 *
 * <p>
 * Matching is a trimmed, case-sensitive exact match on the option label — the same rule
 * as the old single-select CHOICE scoring.
 */
@Component
public class ChoiceScorer implements QuestionScorer {

	private final ObjectMapper objectMapper;

	public ChoiceScorer(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	@Override
	public QuizQuestionType type() {
		return QuizQuestionType.CHOICE;
	}

	@Override
	public double score(QuizQuestion question, String answer) {
		List<QuestionOption> options = QuestionOptions.parse(question.getOptions(), objectMapper);
		if (options.isEmpty()) {
			return 0.0;
		}
		Set<String> selected = selectedOptionTexts(answer).stream().map(String::trim).collect(Collectors.toSet());
		List<QuestionOption> matched = options.stream()
			.filter(option -> selected.contains(option.text().trim()))
			.toList();
		return Aggregator.score(QuestionOptions.strategy(question), options, matched);
	}

	/**
	 * The answer is a JSON array of the selected option texts; a bare string is tolerated
	 * as a single selection (so single-choice answers still work).
	 */
	private List<String> selectedOptionTexts(String answer) {
		if (answer == null || answer.isBlank()) {
			return List.of();
		}
		try {
			List<String> selected = objectMapper.readValue(answer, new TypeReference<List<String>>() {
			});
			return selected == null ? List.of() : selected;
		}
		catch (JsonProcessingException e) {
			return List.of(answer);
		}
	}

}

package com.homework.service.quiz;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.quiz.MatchPair;
import com.homework.dto.quiz.QuestionOption;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.ScorerStrategy;
import com.homework.util.Json;

import java.util.List;

/**
 * Shared helpers for reading a {@link QuizQuestion}'s scored options and strategy out of
 * its JSON column, plus serializing them back. Lives in the same package as the scorers
 * and {@link QuizService} so all of them read and write the options in exactly one way.
 */
public final class QuestionOptions {

	private QuestionOptions() {
	}

	/**
	 * Parses the {@code options} JSON column into scored items (empty when
	 * blank/unreadable).
	 */
	public static List<QuestionOption> parse(String json, ObjectMapper objectMapper) {
		if (json == null || json.isBlank()) {
			return List.of();
		}
		try {
			List<QuestionOption> options = objectMapper.readValue(json, new TypeReference<List<QuestionOption>>() {
			});
			return options == null ? List.of() : options;
		}
		catch (JsonProcessingException e) {
			return List.of();
		}
	}

	/** Serializes scored items to the JSON column (null when there are none). */
	static String serialize(List<QuestionOption> options, ObjectMapper objectMapper) {
		return (options == null || options.isEmpty()) ? null : Json.serialize(objectMapper, options);
	}

	/**
	 * Parses the {@code options} JSON column into the stored match pairs of a MATCH
	 * question (empty when blank/unreadable — e.g. for the other question types).
	 */
	public static List<MatchPair> parsePairs(String json, ObjectMapper objectMapper) {
		if (json == null || json.isBlank()) {
			return List.of();
		}
		try {
			List<MatchPair> pairs = objectMapper.readValue(json, new TypeReference<List<MatchPair>>() {
			});
			return pairs == null ? List.of() : pairs;
		}
		catch (JsonProcessingException e) {
			return List.of();
		}
	}

	/** Serializes match pairs to the JSON column (null when there are none). */
	static String serializePairs(List<MatchPair> pairs, ObjectMapper objectMapper) {
		return (pairs == null || pairs.isEmpty()) ? null : Json.serialize(objectMapper, pairs);
	}

	/**
	 * The question's strategy, defaulting to {@link ScorerStrategy#PARTIAL_CREDIT} when
	 * unset.
	 */
	static ScorerStrategy strategy(QuizQuestion question) {
		return question.getScorerStrategy() != null ? question.getScorerStrategy() : ScorerStrategy.PARTIAL_CREDIT;
	}

}

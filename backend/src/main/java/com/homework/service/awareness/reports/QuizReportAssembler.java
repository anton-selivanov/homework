package com.homework.service.awareness.reports;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.quiz.MatchPair;
import com.homework.dto.quiz.QuestionOption;
import com.homework.carrier.Errand;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.service.product.ProductSource;
import com.homework.service.quiz.QuestionOptions;
import com.homework.service.quiz.ScoringService;
import com.homework.service.record.RecordStateReader;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Renders the per-question "latest attempt" detail section of a QUIZ errand report: each
 * question's prompt, the submitted answer, the correct answer (CHOICE options, ORDER
 * sequence, MATCH/SORT pairs, or TEXT keywords), and the per-question score.
 *
 * <p>
 * Extracted from {@link ReportService} so the report service stays focused on the
 * report-post lifecycle (upsert / lookup / delete / habit-reset) and the quiz-scoring
 * concerns (the {@link ScoringService}, the question repository, and the answer JSON
 * parsing) live in one place. Option reading reuses the shared {@link QuestionOptions}
 * helper rather than parsing the JSON column by hand.
 */
@Component
public class QuizReportAssembler {

	private final ScoringService scoringService;

	private final ProductSource productSource;

	private final ObjectMapper objectMapper;

	public QuizReportAssembler(ScoringService scoringService, ProductSource productSource, ObjectMapper objectMapper) {
		this.scoringService = scoringService;
		this.productSource = productSource;
		this.objectMapper = objectMapper;
	}

	/**
	 * Builds the detail section for {@code latest}: the metadata, a "Latest attempt"
	 * heading, and one block per answered question (score, prompt, answer, correct
	 * answer/keywords).
	 */
	public String buildDetail(RecordStateReader.Submission latest, Errand errand) {
		StringBuilder sb = new StringBuilder();
		StringBuilder meta = new StringBuilder();
		ReportRenderer.appendMeta(meta, errand);
		sb.append(meta);
		sb.append("\n## \uD83D\uDCDD Latest attempt\n\n");
		String answersJson = latest.answersJson();
		if (answersJson == null || answersJson.isBlank()) {
			sb.append("_No answers recorded._\n");
			return sb.toString();
		}
		List<AnswerEntry> answers;
		try {
			answers = parseAnswers(answersJson);
		}
		catch (RuntimeException e) {
			// Only a malformed answers JSON reaches here; anything else (DB, scoring) is
			// a
			// real error and must surface as a 500 via the global handler, not as "no
			// answers".
			sb.append("_Could not parse answers._\n");
			return sb.toString();
		}
		if (answers.isEmpty()) {
			sb.append("_No answers recorded._\n");
			return sb.toString();
		}
		List<UUID> qIds = answers.stream().map(AnswerEntry::questionId).distinct().toList();
		Map<UUID, QuizQuestion> qs = productSource.questionsByIds(qIds)
			.stream()
			.collect(Collectors.toMap(QuizQuestion::getId, Function.identity()));
		for (AnswerEntry a : answers) {
			QuizQuestion q = qs.get(a.questionId());
			if (q == null) {
				continue;
			}
			double s = scoringService.score(q, a.text());
			sb.append(s >= 1.0 ? "\u2705" : (s > 0 ? "\u26A0\uFE0F" : "\u274C"))
				.append(" **")
				.append(q.getPrompt())
				.append("**  \n");
			// ORDER answers read better as a sequence ("a \u2192 b") than as a list.
			String separator = q.getType() == QuizQuestionType.ORDER ? " \u2192 " : ", ";
			sb.append("   Your answer: ").append(displayAnswer(a.text(), separator)).append("  \n");
			appendCorrectAnswer(sb, q);
			sb.append("   Score: ").append(Math.round(s * 100)).append("%\n\n");
		}
		return sb.toString();
	}

	/**
	 * The correct-answer line: the fully-scoring CHOICE options, the ORDER items in their
	 * stored (correct) sequence, the MATCH/SORT stored pairs (left → right), or the TEXT
	 * keywords.
	 */
	private void appendCorrectAnswer(StringBuilder sb, QuizQuestion q) {
		if (q.getType() == QuizQuestionType.MATCH || q.getType() == QuizQuestionType.SORT) {
			List<MatchPair> pairs = QuestionOptions.parsePairs(q.getOptions(), objectMapper);
			String correct = pairs.stream()
				.map(p -> p.left() + " \u2192 " + p.right())
				.collect(Collectors.joining(", "));
			sb.append("   Correct: ").append(correct.isEmpty() ? "(none)" : correct).append("  \n");
			return;
		}
		List<QuestionOption> opts = QuestionOptions.parse(q.getOptions(), objectMapper);
		if (opts.isEmpty()) {
			return;
		}
		if (q.getType() == QuizQuestionType.CHOICE) {
			String correct = opts.stream()
				.filter(o -> o.score() != null && o.score().doubleValue() > 0)
				.map(QuestionOption::text)
				.collect(Collectors.joining(", "));
			sb.append("   Correct: ").append(correct.isEmpty() ? "(none)" : correct).append("  \n");
		}
		else if (q.getType() == QuizQuestionType.ORDER) {
			String correct = opts.stream().map(QuestionOption::text).collect(Collectors.joining(" \u2192 "));
			sb.append("   Correct order: ").append(correct.isEmpty() ? "(none)" : correct).append("  \n");
		}
		else {
			String keywords = opts.stream().map(QuestionOption::text).collect(Collectors.joining(", "));
			sb.append("   Keywords: ").append(keywords.isEmpty() ? "(none)" : keywords).append("  \n");
		}
	}

	/**
	 * Strips the JSON-array wrapper / surrounding quotes so a multi-select answer reads
	 * like the correct-answer line ("a, b") rather than its stored form ('["a","b"]').
	 * {@code separator} joins array items (", " for CHOICE, " → " for ORDER). A
	 * MATCH/SORT answer is a list of [left, right] pairs: each pair reads as "left →
	 * right", joined by ", ".
	 */
	private String displayAnswer(String raw, String separator) {
		if (raw == null || raw.isBlank()) {
			return "(none)";
		}
		String trimmed = raw.trim();
		if (trimmed.startsWith("[")) {
			try {
				List<String> vals = objectMapper.readValue(trimmed, new TypeReference<List<String>>() {
				});
				return vals.isEmpty() ? "(none)" : String.join(separator, vals);
			}
			catch (Exception e) {
				// A MATCH/SORT answer is a list of [left, right] pairs — render each
				// pair.
				try {
					List<List<String>> pairs = objectMapper.readValue(trimmed, new TypeReference<>() {
					});
					if (!pairs.isEmpty() && pairs.stream().allMatch(p -> p.size() == 2)) {
						return pairs.stream()
							.map(p -> p.get(0) + " \u2192 " + p.get(1))
							.collect(Collectors.joining(", "));
					}
				}
				catch (Exception ignored) {
				}
			}
		}
		if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length() >= 2) {
			return trimmed.substring(1, trimmed.length() - 1);
		}
		return trimmed;
	}

	/** One answered question of a submission's {@code details.answers} entry. */
	private record AnswerEntry(UUID questionId, String text) {

	}

	/**
	 * The submission's per-question answers from its record's {@code details.answers}
	 * array. Both entry shapes are accepted (the live writer's {@code {questionId,
	 * value}} and record copies' {@code {questionId, answer}}); an entry without a
	 * question id is skipped (never fatal — D22). A malformed array is a real error and
	 * surfaces as a 500 via the global handler.
	 */
	private List<AnswerEntry> parseAnswers(String answersJson) {
		try {
			JsonNode arr = objectMapper.readTree(answersJson);
			if (arr == null || !arr.isArray()) {
				return List.of();
			}
			List<AnswerEntry> out = new ArrayList<>();
			for (JsonNode node : arr) {
				if (node == null || !node.isObject()) {
					continue;
				}
				JsonNode id = node.get("questionId");
				if (id == null) {
					continue;
				}
				String text = null;
				for (String key : List.of("value", "answer")) {
					JsonNode v = node.get(key);
					if (v != null && !v.isNull()) {
						text = v.isTextual() ? v.asText() : v.toString();
						break;
					}
				}
				try {
					out.add(new AnswerEntry(UUID.fromString(id.asText()), text));
				}
				catch (IllegalArgumentException e) {
					continue; // a non-UUID question id — tolerated read, skipped
				}
			}
			return out;
		}
		catch (JsonProcessingException e) {
			throw new IllegalStateException("Corrupt quiz-submission answers JSON: " + answersJson, e);
		}
	}

}

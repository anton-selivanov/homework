package com.homework.service.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.quiz.MatchPair;
import com.homework.dto.quiz.QuestionOption;
import com.homework.dto.quiz.QuestionTakeResponse;
import com.homework.dto.quiz.QuizLinkRequest;
import com.homework.dto.quiz.QuizSubmitRequest;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.security.ErrandSeal;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.product.ProductSource;
import com.homework.service.quiz.QuestionOptions;
import com.homework.service.quiz.QuizLookup;
import com.homework.service.quiz.ScoringService;
import com.homework.service.record.SubmitRecorder;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.reports.ReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The QUIZ errand kind: linking a reusable question pool to an errand, and submitting
 * answers against it (scored via {@link ScoringService}).
 */
@Service
public class ErrandQuizService {

	private static final Logger log = LoggerFactory.getLogger(ErrandQuizService.class);

	private final ErrandLookup lookup;

	private final ErrandEnricher enricher;

	private final QuizLookup quizLookup;

	/**
	 * The read source: the quiz's questions come from the product table (the bank is
	 * product-primary).
	 */
	private final ProductSource productSource;

	private final ScoringService scoringService;

	private final ObjectMapper objectMapper;

	private final AuditService auditService;

	private final ReportService reportService;

	private final SubmitRecorder submitRecorder;

	/**
	 * The write path: the quiz link lives on the ticket (its {@code references} +
	 * {@code specs.shuffle}) — re-stamped here at write time.
	 */
	private final AssignmentWrites assignmentWrites;

	public ErrandQuizService(ErrandLookup lookup, ErrandEnricher enricher, QuizLookup quizLookup,
			ProductSource productSource, ScoringService scoringService, ObjectMapper objectMapper,
			AuditService auditService, ReportService reportService, SubmitRecorder submitRecorder,
			AssignmentWrites assignmentWrites) {
		this.lookup = lookup;
		this.enricher = enricher;
		this.quizLookup = quizLookup;
		this.productSource = productSource;
		this.scoringService = scoringService;
		this.objectMapper = objectMapper;
		this.auditService = auditService;
		this.reportService = reportService;
		this.submitRecorder = submitRecorder;
		this.assignmentWrites = assignmentWrites;
	}

	@Transactional
	public ErrandResponse linkQuiz(UUID errandId, QuizLinkRequest req) {
		Errand errand = lookup.requireKind(errandId, ErrandKind.QUIZ);
		ErrandSeal.assertCanEdit(errand);
		Quiz quiz = quizLookup.require(req.quizId());
		assertSameSubject(errand, quiz);
		errand.setQuizId(quiz.getId());
		errand.setQuizShuffle(Boolean.TRUE.equals(req.shuffle()));
		// The quiz link is the ticket's (its references + specs.shuffle) — re-stamp it in
		// this transaction.
		assignmentWrites.writeErrand(errand);
		auditService.log(AuditAction.ERRAND_QUIZ_LINK, "Quiz " + req.quizId() + " linked to errand " + errandId);
		log.info("Quiz {} linked to errand {}", req.quizId(), errandId);
		return enricher.enrichOne(errand);
	}

	/**
	 * A quiz may only be linked to a QUIZ errand in the same subject. When either side
	 * has no subject there is nothing to compare, so the link is allowed; when both carry
	 * a subject and they differ, the link would cross subjects and is rejected. This is
	 * the authoritative guard — the picker filter is the other layer of the same rule.
	 */
	private void assertSameSubject(Errand errand, Quiz quiz) {
		UUID errandSubject = errand.getSubjectId();
		UUID quizSubject = quiz.getSubjectId();
		if (errandSubject != null && quizSubject != null && !errandSubject.equals(quizSubject)) {
			throw new BadRequestException("Quiz " + quiz.getId() + " is in a different subject than errand "
					+ errand.getId() + " and cannot be linked");
		}
	}

	@Transactional
	public ErrandResponse submitQuiz(UUID errandId, QuizSubmitRequest req) {
		Errand errand = lookup.requireKind(errandId, ErrandKind.QUIZ);
		if (errand.getQuizId() == null) {
			throw new BadRequestException("No quiz is linked to errand " + errandId);
		}

		Set<UUID> questionIds = req.answers()
			.stream()
			.map(QuizSubmitRequest.Answer::questionId)
			.collect(Collectors.toSet());
		Map<UUID, QuizQuestion> byId = productSource.questionsByIds(questionIds)
			.stream()
			.collect(Collectors.toMap(QuizQuestion::getId, Function.identity()));

		int total = req.answers().size();
		double totalScore = 0.0;
		for (QuizSubmitRequest.Answer answer : req.answers()) {
			QuizQuestion question = byId.get(answer.questionId());
			if (question != null) {
				totalScore += scoringService.score(question, answer.answer());
			}
		}
		double score = total == 0 ? 0.0 : totalScore / total;

		Instant submittedAt = Instant.now();

		// The submission is recorded as a product — one answer per answered question —
		// plus a record (the submission fact), appended in this same transaction.
		Map<UUID, String> prompts = byId.values()
			.stream()
			.filter(question -> question.getPrompt() != null)
			.collect(Collectors.toMap(QuizQuestion::getId, QuizQuestion::getPrompt));
		submitRecorder.recordQuizTake(errandId, errand.getAssigneeId(), errand.getQuizId(),
				req.answers()
					.stream()
					.map(answer -> new SubmitRecorder.SubmittedAnswer(answer.questionId(), answer.answer()))
					.toList(),
				prompts, score, total, submittedAt);

		auditService.log(AuditAction.ERRAND_QUIZ_SUBMIT,
				"Quiz on errand " + errandId + ": score " + score + " over " + total + " question(s)");
		log.info("Quiz submitted on errand {}: score={} over {} question(s)", errandId, score, total);
		reportService.upsertQuizReport(errand);
		return enricher.enrichOne(errand);
	}

	/**
	 * Returns the SANITIZED questions for a QUIZ errand so it can be taken: each
	 * question's prompt plus (for CHOICE) its option labels. The answer key is never
	 * exposed — no item scores, and TEXT keywords are withheld entirely (they ARE the
	 * answer) — so taking a quiz cannot leak the correct answers.
	 *
	 * <p>
	 * The linked pool's {@code shuffle} setting is honored when selecting which questions
	 * to present.
	 */
	@Transactional(readOnly = true)
	public List<QuestionTakeResponse> takeQuestions(UUID errandId) {
		Errand errand = lookup.requireKind(errandId, ErrandKind.QUIZ);
		if (errand.getQuizId() == null) {
			throw new BadRequestException("No quiz is linked to errand " + errandId);
		}

		List<QuizQuestion> questions = new ArrayList<>(productSource.questionsOfQuiz(errand.getQuizId()));
		if (Boolean.TRUE.equals(errand.getQuizShuffle())) {
			Collections.shuffle(questions);
		}

		return questions.stream().map(this::toTakeResponse).toList();
	}

	private QuestionTakeResponse toTakeResponse(QuizQuestion question) {
		if (question.getType() == QuizQuestionType.SORT) {
			List<MatchPair> pairs = QuestionOptions.parsePairs(question.getOptions(), objectMapper);
			// Cards (left) are unique by validation; areas (right) may repeat — dedupe
			// them
			// (trimmed, first-seen order, like the scorer's key) into the bin labels.
			List<String> cards = pairs.stream().map(MatchPair::left).toList();
			List<String> areas = pairs.stream()
				.map(p -> p.right().trim())
				.filter(area -> !area.isEmpty())
				.distinct()
				.toList();
			return new QuestionTakeResponse(question.getId(), question.getPrompt(), question.getType(),
					shuffledAwayFrom(cards), shuffledAwayFrom(areas));
		}
		return new QuestionTakeResponse(question.getId(), question.getPrompt(), question.getType(),
				optionTextsForTaking(question), List.of());
	}

	/**
	 * CHOICE: the option labels (no scores). ORDER: the item labels, SHUFFLED so the
	 * presented order never equals the stored (correct) order — the stored order IS the
	 * answer key. MATCH: the N match pairs cut into their two sets — the first half the
	 * LEFT items, the second half the RIGHT items — each set SHUFFLED away from its
	 * stored order, so the presented positions never hint the stored pairing. TEXT:
	 * nothing (keywords are the answer).
	 */
	private List<String> optionTextsForTaking(QuizQuestion question) {
		if (question.getType() == QuizQuestionType.MATCH) {
			List<MatchPair> pairs = QuestionOptions.parsePairs(question.getOptions(), objectMapper);
			List<String> lefts = pairs.stream().map(MatchPair::left).toList();
			List<String> rights = pairs.stream().map(MatchPair::right).toList();
			List<String> presented = new ArrayList<>(shuffledAwayFrom(lefts));
			presented.addAll(shuffledAwayFrom(rights));
			return presented;
		}
		List<String> texts = QuestionOptions.parse(question.getOptions(), objectMapper)
			.stream()
			.map(QuestionOption::text)
			.toList();
		if (question.getType() == QuizQuestionType.CHOICE) {
			return texts;
		}
		if (question.getType() == QuizQuestionType.ORDER) {
			return shuffledAwayFrom(texts);
		}
		return List.of();
	}

	/**
	 * A random permutation of {@code texts} that differs from the stored order (the
	 * correct sequence), so presenting an ORDER question never hands out the answer. A
	 * deterministic fallback swap guarantees the difference when the items are not all
	 * identical.
	 */
	private List<String> shuffledAwayFrom(List<String> storedOrder) {
		if (storedOrder.size() < 2) {
			return storedOrder;
		}
		List<String> shuffled = new ArrayList<>(storedOrder);
		Collections.shuffle(shuffled);
		if (shuffled.equals(storedOrder)) {
			// Guarantee it differs (when the items are not all identical — then the
			// order carries no information and any order is fine): swap the first
			// element with the first element that differs from it.
			for (int i = 1; i < shuffled.size(); i++) {
				if (!shuffled.get(i).equals(shuffled.get(0))) {
					Collections.swap(shuffled, 0, i);
					break;
				}
			}
		}
		return shuffled;
	}

}

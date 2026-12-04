package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.quiz.MatchPair;
import com.homework.dto.quiz.QuestionCreateRequest;
import com.homework.dto.quiz.QuestionOption;
import com.homework.dto.quiz.QuestionResponse;
import com.homework.dto.quiz.QuestionUpdateRequest;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.exception.BadRequestException;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.util.PartialUpdate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * CRUD for individual quiz questions within a quiz. Extracted from {@link QuizService} so
 * quiz-level and question-level concerns stay separate.
 */
@Service
public class QuestionService {

	private static final Logger log = LoggerFactory.getLogger(QuestionService.class);

	private final AuditService auditService;

	private final ObjectMapper objectMapper;

	private final QuizLookup quizLookup;

	/**
	 * The read source: the read below fetches its rows from the {@code product} table.
	 */
	private final ProductSource productSource;

	/**
	 * The write path: the question create/update/delete persist their product rows at
	 * write time.
	 */
	private final ProductWrites productWrites;

	public QuestionService(AuditService auditService, ObjectMapper objectMapper, QuizLookup quizLookup,
			ProductSource productSource, ProductWrites productWrites) {
		this.auditService = auditService;
		this.objectMapper = objectMapper;
		this.quizLookup = quizLookup;
		this.productSource = productSource;
		this.productWrites = productWrites;
	}

	@Transactional(readOnly = true)
	public List<QuestionResponse> listQuestions(UUID quizId) {
		quizLookup.require(quizId);
		// The quiz's questions in member order, read from product (the options JSON is
		// the array verbatim — items and MATCH/SORT pairs both survive).
		return productSource.questionsOfQuiz(quizId).stream().map(this::toQuestionResponse).toList();
	}

	@Transactional
	public QuestionResponse addQuestion(UUID quizId, QuestionCreateRequest req) {
		quizLookup.require(quizId);
		QuizQuestion question = new QuizQuestion();
		// The question is product-primary: its id is a fresh UUID and the write appends
		// it to the quiz's member list.
		question.setId(productWrites.nextQuestionId());
		question.setQuizId(quizId);
		question.setPrompt(req.prompt());
		question.setType(req.type());
		if (req.matchPairs() != null) {
			question.setOptions(QuestionOptions.serializePairs(req.matchPairs(), objectMapper));
		}
		else if (req.options() != null) {
			question.setOptions(QuestionOptions.serialize(req.options(), objectMapper));
		}
		if (req.scorerStrategy() != null) {
			question.setScorerStrategy(req.scorerStrategy());
		}
		validateQuestion(question);
		productWrites.writeQuestion(quizId, question);
		auditService.log(AuditAction.POOL_QUESTION_ADD, "Question added to quiz " + quizId);
		log.info("Question added to quiz {}: prompt=\"{}\"", quizId, req.prompt());
		return toQuestionResponse(question);
	}

	@Transactional
	public QuestionResponse updateQuestion(UUID id, QuestionUpdateRequest req) {
		QuizQuestion question = requireQuestion(id);
		PartialUpdate.required(req.prompt(), question::setPrompt);
		PartialUpdate.present(req.type(), question::setType);
		if (req.matchPairs() != null) {
			question.setOptions(QuestionOptions.serializePairs(req.matchPairs(), objectMapper));
		}
		else if (req.options() != null) {
			question.setOptions(QuestionOptions.serialize(req.options(), objectMapper));
		}
		if (req.scorerStrategy() != null) {
			question.setScorerStrategy(req.scorerStrategy());
		}
		validateQuestion(question);
		productWrites.writeQuestion(question.getQuizId(), question);
		auditService.log(AuditAction.POOL_QUESTION_UPDATE, "Question updated: id=" + id);
		return toQuestionResponse(question);
	}

	@Transactional
	public void deleteQuestion(UUID id) {
		QuizQuestion question = requireQuestion(id);
		// The question product row + its member slot in the quiz go together.
		productWrites.deleteQuestionRow(question.getQuizId(), id);
		auditService.log(AuditAction.POOL_QUESTION_DELETE, "Question deleted: id=" + id);
	}

	// ------------------------------------------------------------------
	// Helpers
	// ------------------------------------------------------------------

	private QuizQuestion requireQuestion(UUID id) {
		// The bank is product-primary: the question row + its owning quiz come from the
		// product table.
		return productSource.questionById(id);
	}

	private QuestionResponse toQuestionResponse(QuizQuestion q) {
		return new QuestionResponse(q.getId(), q.getQuizId(), q.getPrompt(), q.getType(),
				QuestionOptions.parse(q.getOptions(), objectMapper),
				QuestionOptions.parsePairs(q.getOptions(), objectMapper), QuestionOptions.strategy(q));
	}

	/**
	 * Enforces the question invariants: a CHOICE question needs at least two scored
	 * options; a TEXT question at least one keyword; an ORDER question at least two items
	 * (its options array, in stored order, is the answer key); a MATCH question at least
	 * two pairs with no repeated item within a set (the stored pairs are the answer key);
	 * a SORT question at least two cards, no repeated card, and at least two distinct
	 * areas (several cards may share an area — that is the point of sorting); and an
	 * ALL_OR_NOTHING question must offer at least one fully-correct (1.0) item or it can
	 * never be answered perfectly — except for ORDER, MATCH, and SORT, where item weights
	 * are ignored (the whole sequence / pair set is the key). ORDER, MATCH, and SORT
	 * questions don't support BEST_PICK.
	 */
	private void validateQuestion(QuizQuestion question) {
		if (QuizQuestionType.SORT.equals(question.getType())) {
			List<MatchPair> pairs = QuestionOptions.parsePairs(question.getOptions(), objectMapper);
			if (pairs.size() < 2) {
				throw new BadRequestException("A sort question needs at least two cards to place");
			}
			long cards = pairs.stream().map(p -> p.left().trim()).distinct().count();
			if (cards != pairs.size()) {
				throw new BadRequestException("A sort question cannot repeat a card — each card goes into one area");
			}
			long areas = pairs.stream().map(p -> p.right().trim()).distinct().count();
			if (areas < 2) {
				throw new BadRequestException("A sort question needs at least two distinct areas to sort into");
			}
			if (QuestionOptions.strategy(question) == ScorerStrategy.BEST_PICK) {
				throw new BadRequestException(
						"A sort question cannot use the best-pick strategy; use partial credit or all-or-nothing");
			}
			return;
		}
		if (QuizQuestionType.MATCH.equals(question.getType())) {
			List<MatchPair> pairs = QuestionOptions.parsePairs(question.getOptions(), objectMapper);
			if (pairs.size() < 2) {
				throw new BadRequestException("A match question needs at least two pairs");
			}
			long lefts = pairs.stream().map(p -> p.left().trim()).distinct().count();
			long rights = pairs.stream().map(p -> p.right().trim()).distinct().count();
			if (lefts != pairs.size() || rights != pairs.size()) {
				throw new BadRequestException("A match question cannot repeat an item within one of its two sets");
			}
			if (QuestionOptions.strategy(question) == ScorerStrategy.BEST_PICK) {
				throw new BadRequestException(
						"A match question cannot use the best-pick strategy; use partial credit or all-or-nothing");
			}
			return;
		}

		List<QuestionOption> options = QuestionOptions.parse(question.getOptions(), objectMapper);
		boolean isChoice = QuizQuestionType.CHOICE.equals(question.getType());
		boolean isOrder = QuizQuestionType.ORDER.equals(question.getType());
		int minimum = (isChoice || isOrder) ? 2 : 1;
		if (options.size() < minimum) {
			throw new BadRequestException(isChoice ? "A choice question needs at least two options" : isOrder
					? "An order question needs at least two items" : "A text question needs at least one keyword");
		}
		if (isOrder && QuestionOptions.strategy(question) == ScorerStrategy.BEST_PICK) {
			throw new BadRequestException(
					"An order question cannot use the best-pick strategy; use partial credit or all-or-nothing");
		}
		if (!isOrder && QuestionOptions.strategy(question) == ScorerStrategy.ALL_OR_NOTHING
				&& options.stream().noneMatch(o -> o.score() != null && o.score().doubleValue() >= 1.0)) {
			throw new BadRequestException("An all-or-nothing question needs at least one fully-correct (1.0) option");
		}
	}

}

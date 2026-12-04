package com.homework.service.quiz;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.subject.SubjectLookup;

import com.homework.dto.quiz.QuizCreateRequest;
import com.homework.dto.quiz.QuizResponse;
import com.homework.dto.quiz.QuizUpdateRequest;
import com.homework.carrier.Quiz;
import com.homework.carrier.Subject;
import com.homework.exception.BadRequestException;
import com.homework.service.assignment.ErrandSource;
import com.homework.util.Maps;
import com.homework.util.PartialUpdate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Objects;

/**
 * Quiz (question bank) authoring: quizzes and the questions within them.
 *
 * <p>
 * A quiz is a reusable set of questions that QUIZ errands point at (via
 * {@code Errand.quizId}). Each question's scored items (CHOICE options / TEXT keywords)
 * are stored as a JSON array of {@code {text, score}} objects (JSONB column) and
 * re-surfaced as {@code List<QuestionOption>}; the {@code scorerStrategy} decides how the
 * matched items' scores combine. Deleting a quiz that is still referenced by an errand is
 * rejected so no errand loses its quiz.
 */
@Service
public class QuizService {

	private static final Logger log = LoggerFactory.getLogger(QuizService.class);

	private final ErrandSource errandSource;

	private final AuditService auditService;

	private final SubjectLookup subjectLookup;

	private final SubjectAccess subjectAccess;

	/**
	 * The read source: the quiz list/get reads fetch their rows from the {@code product}
	 * table; the bank is product-primary.
	 */
	private final ProductSource productSource;

	/**
	 * The write path: the quiz create/update/delete persist their product rows at write
	 * time, under the stable product id (new ids are fresh UUIDs).
	 */
	private final ProductWrites productWrites;

	public QuizService(ErrandSource errandSource, AuditService auditService, SubjectLookup subjectLookup,
			SubjectAccess subjectAccess, ProductSource productSource, ProductWrites productWrites) {
		this.errandSource = errandSource;
		this.auditService = auditService;
		this.subjectLookup = subjectLookup;
		this.subjectAccess = subjectAccess;
		this.productSource = productSource;
		this.productWrites = productWrites;
	}

	// ------------------------------------------------------------------
	// Reads
	// ------------------------------------------------------------------

	@Transactional(readOnly = true)
	public List<QuizResponse> listQuizzes() {
		// The read travels the product API: the quizzes are the ["quiz"] rows restored
		// to the wire-shaped Quiz carriers.
		List<Quiz> quizzes = subjectAccess.filterVisible(productSource.quizzes(), Quiz::getSubjectId);
		List<UUID> subjectIds = quizzes.stream().map(Quiz::getSubjectId).filter(Objects::nonNull).distinct().toList();
		Map<UUID, String> subjectNames = subjectLookup.namesFor(subjectIds);
		Map<UUID, Integer> counts = productSource.questionCountsForQuizzes(quizzes.stream().map(Quiz::getId).toList());
		return quizzes.stream()
			.map(q -> new QuizResponse(q.getId(), q.getTitle(), q.getSubjectId(),
					Maps.getOrNull(subjectNames, q.getSubjectId()), counts.getOrDefault(q.getId(), 0)))
			.toList();
	}

	@Transactional(readOnly = true)
	public QuizResponse getQuiz(UUID id) {
		// quizById carries the 404 contract; visibility is asserted as before.
		Quiz quiz = productSource.quizById(id);
		subjectAccess.assertSubjectVisible(quiz.getSubjectId());
		UUID subjectId = quiz.getSubjectId();
		Map<UUID, String> subjectNames = subjectLookup.namesFor(subjectId == null ? List.of() : List.of(subjectId));
		return new QuizResponse(quiz.getId(), quiz.getTitle(), subjectId,
				subjectId == null ? null : subjectNames.get(subjectId), productSource.questionCountForQuiz(id));
	}

	// ------------------------------------------------------------------
	// Writes
	// ------------------------------------------------------------------

	@Transactional
	public QuizResponse createQuiz(QuizCreateRequest req) {
		subjectLookup.require(req.subjectId());
		subjectAccess.assertSubjectVisible(req.subjectId());
		// The bank is product-primary: the id is a fresh UUID and the row is written
		// straight into product in this transaction.
		Quiz quiz = new Quiz();
		quiz.setId(productWrites.nextQuizId());
		quiz.setTitle(req.title());
		quiz.setSubjectId(req.subjectId());
		productWrites.writeQuiz(quiz);
		auditService.log(AuditAction.POOL_CREATE,
				"Quiz created: id=" + quiz.getId() + " title=\"" + quiz.getTitle() + "\"");
		log.info("Quiz created: id={}", quiz.getId());
		return toResponse(quiz, 0);
	}

	@Transactional
	public QuizResponse updateQuiz(UUID id, QuizUpdateRequest req) {
		Quiz quiz = productSource.quizById(id);
		subjectAccess.assertSubjectVisible(quiz.getSubjectId());
		Subject subject = subjectLookup.requireIfPresent(req.subjectId());
		if (subject != null) {
			subjectAccess.assertSubjectVisible(subject.getId());
		}
		PartialUpdate.required(req.title(), quiz::setTitle);
		PartialUpdate.present(req.subjectId(), quiz::setSubjectId);
		productWrites.writeQuiz(quiz);
		auditService.log(AuditAction.POOL_UPDATE, "Quiz updated: id=" + id);
		return toResponse(quiz, productSource.questionCountForQuiz(id));
	}

	@Transactional
	public void deleteQuiz(UUID id) {
		Quiz quiz = productSource.quizById(id);
		subjectAccess.assertSubjectVisible(quiz.getSubjectId());
		long inUse = errandSource.all().stream().filter(e -> id.equals(e.getQuizId())).count();
		if (inUse > 0) {
			throw new BadRequestException("Quiz " + id + " is linked to " + inUse + " errand(s); unlink them first");
		}
		// The quiz + its question products (its members) go in one call — the product
		// is the bank.
		productWrites.deleteQuizRow(id);
		auditService.log(AuditAction.POOL_DELETE, "Quiz deleted: id=" + id);
		log.info("Quiz deleted: id={}", id);
	}

	// ------------------------------------------------------------------
	// Helpers
	// ------------------------------------------------------------------

	/** Response for a written quiz: its row + the caller's question count. */
	private QuizResponse toResponse(Quiz quiz, int questionCount) {
		UUID subjectId = quiz.getSubjectId();
		Map<UUID, String> subjectNames = subjectLookup.namesFor(subjectId == null ? List.of() : List.of(subjectId));
		return new QuizResponse(quiz.getId(), quiz.getTitle(), subjectId,
				subjectId == null ? null : subjectNames.get(subjectId), questionCount);
	}

}

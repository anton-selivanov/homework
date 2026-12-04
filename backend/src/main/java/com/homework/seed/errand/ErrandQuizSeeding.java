package com.homework.seed.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import java.util.UUID;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.springframework.stereotype.Component;
import com.homework.seed.SeedData.QuestionSeed;
import com.homework.seed.SeedData.QuizSeed;
import com.homework.seed.SeedData.SubmissionSeed;
import com.homework.service.record.SubmitRecorder;
import com.homework.util.Json;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

/**
 * Seeds the payload of a QUIZ errand: its question pool (find-or-create, keyed by title),
 * the errand→pool link, and an optional pre-scored submission.
 *
 * <p>
 * Split out of the former {@code ErrandSeeder} so each errand kind's seed logic is an
 * independent, testable unit — mirroring the runtime service layer. Invoked by
 * {@link com.homework.seed.ErrandSeeder} once the errand row exists.
 */
@Component
public class ErrandQuizSeeding {

	/**
	 * The quiz bank's read source (refactor plan step 6.1, slice 15): the
	 * find-or-create's "find" half — the shared bank keyed by title, now product rows.
	 */
	private final ProductSource productSource;

	/**
	 * The quiz bank's write path (refactor plan step 6.1, slice 15): a newly seeded quiz
	 * + its questions are products, written at seed time — the same write path the quiz
	 * service uses.
	 */
	private final ProductWrites productWrites;

	private final ObjectMapper objectMapper;

	private final SubmitRecorder submitRecorder;

	public ErrandQuizSeeding(ProductSource productSource, ProductWrites productWrites, ObjectMapper objectMapper,
			SubmitRecorder submitRecorder) {
		this.productSource = productSource;
		this.productWrites = productWrites;
		this.objectMapper = objectMapper;
		this.submitRecorder = submitRecorder;
	}

	/**
	 * Seeds the pool + link (+ optional submission) for a QUIZ errand (a no-op when
	 * absent).
	 */
	public void seed(Errand errand, LocalDate today, UUID subjectId, QuizSeed quiz) {
		if (quiz == null) {
			return;
		}
		// Find-or-create the shared quiz (question bank, keyed by title); populate its
		// questions only when it is created here — the bank is product-primary now
		// (refactor plan step 6.1, slice 15): same find-or-create, product rows.
		List<Quiz> found = productSource.quizzes().stream().filter(q -> quiz.quizTitle().equals(q.getTitle())).toList();
		Quiz createdQuiz = found.isEmpty() ? createPool(subjectId, quiz) : found.get(0);

		// Point the errand at the quiz (the link is the ticket's now; the seeder
		// re-stamps the ticket after this call, the legacy errand row being gone).
		errand.setQuizId(createdQuiz.getId());
		errand.setQuizShuffle(Boolean.TRUE.equals(quiz.shuffle()));

		if (quiz.submission() != null) {
			SubmissionSeed sub = quiz.submission();
			// The seeded take is the record model's work history — one `submission`
			// record (no answers in the seed), the legacy progress shadow having gone
			// with the table's drop.
			submitRecorder.recordQuizTake(errand.getId(), errand.getAssigneeId(), createdQuiz.getId(), List.of(),
					Map.of(), sub.score(), sub.totalCount(), atDayStart(today, sub.submittedDayOffset()) != null
							? atDayStart(today, sub.submittedDayOffset()) : Instant.now());
		}
	}

	/**
	 * Creates the question bank (a {@code ["quiz"]} product + one {@code ["question"]}
	 * product per seed question, each appended to the bank's member list) — the seed-time
	 * write path, the same one {@code QuizService} uses (refactor plan step 6.1, slice
	 * 15).
	 */
	private Quiz createPool(UUID subjectId, QuizSeed quiz) {
		Quiz created = new Quiz();
		created.setId(productWrites.nextQuizId());
		created.setTitle(quiz.quizTitle());
		created.setSubjectId(subjectId);
		productWrites.writeQuiz(created);
		if (quiz.questions() != null) {
			for (QuestionSeed q : quiz.questions()) {
				QuizQuestion question = new QuizQuestion();
				question.setId(productWrites.nextQuestionId());
				question.setQuizId(created.getId());
				question.setPrompt(q.prompt());
				question.setType(QuizQuestionType.valueOf(q.type()));
				question.setOptions(q.options() == null ? null : Json.serialize(objectMapper, q.options()));
				question.setScorerStrategy(q.scorerStrategy() != null ? ScorerStrategy.valueOf(q.scorerStrategy())
						: ScorerStrategy.PARTIAL_CREDIT);
				productWrites.writeQuestion(created.getId(), question);
			}
		}
		return created;
	}

	/**
	 * Local midnight (UTC) {@code dayOffset} days from {@code today}; {@code null} when
	 * absent.
	 */
	private Instant atDayStart(LocalDate today, Integer dayOffset) {
		if (dayOffset == null) {
			return null;
		}
		return today.plusDays(dayOffset).atStartOfDay(ZoneOffset.UTC).toInstant();
	}

}

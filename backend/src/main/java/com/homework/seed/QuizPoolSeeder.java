package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Seeds standalone quiz (question pool) products — the {@code quizzes} section of a seed
 * package. Find-or-create keyed by title (idempotent): a pool whose title already exists
 * is skipped; a new pool is a {@code ["quiz"]} product plus one {@code ["question"]}
 * product per seed question, written through the same {@link ProductWrites} path the quiz
 * service and the QUIZ-errand seeder use.
 */
@Component
public class QuizPoolSeeder {

	private static final Logger log = LoggerFactory.getLogger(QuizPoolSeeder.class);

	private final ProductSource productSource;

	private final ProductWrites productWrites;

	private final ObjectMapper objectMapper;

	public QuizPoolSeeder(ProductSource productSource, ProductWrites productWrites, ObjectMapper objectMapper) {
		this.productSource = productSource;
		this.productWrites = productWrites;
		this.objectMapper = objectMapper;
	}

	/** Creates the given standalone pools (idempotent: an existing title is skipped). */
	public void seed(List<SeedData.QuizPoolSeed> quizzes) {
		if (quizzes == null || quizzes.isEmpty()) {
			return;
		}
		int created = 0;
		for (SeedData.QuizPoolSeed quiz : quizzes) {
			if (quiz.title() == null || quiz.title().isBlank()) {
				continue;
			}
			List<Quiz> found = productSource.quizzes().stream().filter(q -> quiz.title().equals(q.getTitle())).toList();
			if (!found.isEmpty()) {
				log.info("Quiz '{}' already exists - skipping", quiz.title());
				continue;
			}
			created++;
			log.info("Created quiz '{}' (id={})", quiz.title(), createPool(quiz).getId());
		}
		log.info("Quiz pools seeded: {} created", created);
	}

	/**
	 * Creates the question bank (a {@code ["quiz"]} product + one {@code ["question"]}
	 * product per seed question) — the same write path {@code QuizService} uses.
	 */
	private Quiz createPool(SeedData.QuizPoolSeed quiz) {
		Quiz created = new Quiz();
		created.setId(productWrites.nextQuizId());
		created.setTitle(quiz.title());
		productWrites.writeQuiz(created);
		if (quiz.questions() != null) {
			for (SeedData.QuestionSeed questionSeed : quiz.questions()) {
				QuizQuestion question = new QuizQuestion();
				question.setId(productWrites.nextQuestionId());
				question.setQuizId(created.getId());
				question.setPrompt(questionSeed.prompt());
				question.setType(QuizQuestionType.valueOf(questionSeed.type()));
				question.setOptions(
						questionSeed.options() == null ? null : Json.serialize(objectMapper, questionSeed.options()));
				question.setScorerStrategy(questionSeed.scorerStrategy() != null
						? ScorerStrategy.valueOf(questionSeed.scorerStrategy()) : ScorerStrategy.PARTIAL_CREDIT);
				productWrites.writeQuestion(created.getId(), question);
			}
		}
		return created;
	}

}

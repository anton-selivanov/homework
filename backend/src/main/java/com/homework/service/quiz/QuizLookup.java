package com.homework.service.quiz;

import com.homework.carrier.Quiz;
import java.util.UUID;
import com.homework.security.SubjectAccess;
import com.homework.service.product.ProductSource;
import org.springframework.stereotype.Component;

/**
 * Shared quiz lookup used by both {@link QuizService} and {@link QuestionService}: load a
 * quiz (404 if missing) and enforce the acting user's parent/kid visibility. Mirrors the
 * {@code *Lookup} components the other domains use (e.g. {@code ErrandLookup},
 * {@code SubjectLookup}) so the "require the quiz" guard lives in one place instead of
 * being re-implemented by each quiz service.
 */
@Component
public class QuizLookup {

	private final ProductSource productSource;

	private final SubjectAccess subjectAccess;

	public QuizLookup(ProductSource productSource, SubjectAccess subjectAccess) {
		this.productSource = productSource;
		this.subjectAccess = subjectAccess;
	}

	/**
	 * Loads a quiz, 404 if absent, enforcing the acting user's visibility scope.
	 * @throws ResourceNotFoundException if the quiz does not exist
	 */
	public Quiz require(UUID id) {
		Quiz quiz = productSource.quizById(id);
		subjectAccess.assertSubjectVisible(quiz.getSubjectId());
		return quiz;
	}

}

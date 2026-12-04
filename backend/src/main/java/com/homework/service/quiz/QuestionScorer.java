package com.homework.service.quiz;

import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;

/**
 * Scores one answer against one question, producing a 0.0–1.0 question score. Each
 * {@link QuizQuestionType} is backed by exactly one scorer, dispatched by
 * {@link ScoringService}. A scorer determines WHICH of the question's scored items the
 * answer matched; the shared {@link Aggregator} then combines those into the final score
 * per the question's strategy.
 */
public interface QuestionScorer {

	/** The question type this scorer handles. */
	QuizQuestionType type();

	/**
	 * @return a 0.0–1.0 score for {@code answer} against {@code question}.
	 */
	double score(QuizQuestion question, String answer);

}

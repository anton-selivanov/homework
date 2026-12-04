package com.homework.service.quiz;

import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Dispatches answer scoring to the {@link QuestionScorer} registered for a question's
 * {@link QuizQuestionType}, returning a 0.0–1.0 question score.
 *
 * <p>
 * Pluggable by construction: the registry is built from every {@code QuestionScorer} bean
 * (Spring injects the full list), so adding a new question type only requires adding one
 * scorer bean — no change here.
 */
@Service
public class ScoringService {

	private final Map<QuizQuestionType, QuestionScorer> scorers;

	public ScoringService(List<QuestionScorer> scorerBeans) {
		this.scorers = new EnumMap<>(QuizQuestionType.class);
		scorerBeans.forEach(scorer -> scorers.put(scorer.type(), scorer));
	}

	/**
	 * @return a 0.0–1.0 score for {@code answer} against {@code question}. A question
	 * type with no registered scorer scores 0.0.
	 */
	public double score(QuizQuestion question, String answer) {
		QuestionScorer scorer = scorers.get(question.getType());
		return scorer != null ? scorer.score(question, answer) : 0.0;
	}

}

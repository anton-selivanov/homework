package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The quiz-pool seeder: creates a standalone question bank (a quiz product + one question
 * product per seed question) through the shared write path, find-or-create keyed by title
 * so a re-run is a no-op.
 */
class QuizPoolSeederTest {

	private ProductSource productSource;

	private ProductWrites productWrites;

	private QuizPoolSeeder seeder;

	@BeforeEach
	void setUp() {
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		seeder = new QuizPoolSeeder(productSource, productWrites, new ObjectMapper());
	}

	@Test
	void createsThePoolAndItsQuestions() {
		when(productSource.quizzes()).thenReturn(List.of());
		when(productWrites.nextQuizId()).thenReturn(UUID.randomUUID());
		when(productWrites.nextQuestionId()).thenReturn(UUID.randomUUID(), UUID.randomUUID());
		SeedData.QuestionSeed question = new SeedData.QuestionSeed("Q?", "TEXT",
				List.of(new SeedData.QuestionOptionSeed("answer", 1.0)), "PARTIAL_CREDIT");
		seeder.seed(List.of(new SeedData.QuizPoolSeed("Math Bank", true, List.of(question, question))));

		verify(productWrites).writeQuiz(any(Quiz.class));
		verify(productWrites, times(2)).writeQuestion(any(UUID.class), any(QuizQuestion.class));
	}

	@Test
	void skipsAPoolThatAlreadyExists() {
		Quiz existing = new Quiz();
		existing.setId(UUID.randomUUID());
		existing.setTitle("Math Bank");
		when(productSource.quizzes()).thenReturn(List.of(existing));

		seeder.seed(List.of(new SeedData.QuizPoolSeed("Math Bank", true, List.of())));

		verify(productWrites, never()).writeQuiz(any(Quiz.class));
	}

	@Test
	void isANoOpWhenThereAreNoPools() {
		seeder.seed(null);
		seeder.seed(List.of());

		verify(productWrites, never()).writeQuiz(any(Quiz.class));
	}

}

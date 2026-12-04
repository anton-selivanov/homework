package com.homework.service.quiz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.quiz.MatchPair;
import com.homework.dto.quiz.QuestionCreateRequest;
import com.homework.dto.quiz.QuestionOption;
import com.homework.dto.quiz.QuestionResponse;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies question invariants: options are JSON-serialized to the JSONB column and
 * re-surfaced as a list.
 */
class QuestionServiceTest {

	private AuditService auditService;

	private SubjectAccess subjectAccess;

	private ProductSource productSource;

	private ProductWrites productWrites;

	private QuestionService service;

	private static final UUID quizId = UUID.randomUUID();

	private static final UUID questionId = UUID.randomUUID();

	private static final UUID question22 = UUID.randomUUID();

	private static final UUID question23 = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		auditService = mock(AuditService.class);
		subjectAccess = mock(SubjectAccess.class);
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		service = new QuestionService(auditService, new ObjectMapper(), new QuizLookup(productSource, subjectAccess),
				productSource, productWrites);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private void authenticate() {
		User user = new User();
		user.setId(1L);
		user.setUsername("admin");
		user.setRole(com.homework.carrier.Role.ADMIN);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(user, null,
				List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name())));
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	@Test
	void addQuestionStoresOptionsAsJsonAndSurfacesThem() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());
		QuizQuestion saved = new QuizQuestion();
		saved.setId(questionId);
		saved.setQuizId(quizId);
		saved.setPrompt("What is X?");
		saved.setOptions("[{\"text\":\"A\",\"score\":0.0},{\"text\":\"B\",\"score\":1.0}]");
		saved.setScorerStrategy(ScorerStrategy.ALL_OR_NOTHING);

		QuestionResponse response = service.addQuestion(quizId,
				new QuestionCreateRequest("What is X?", QuizQuestionType.CHOICE, List
					.of(new QuestionOption("A", new BigDecimal("0.0")), new QuestionOption("B", new BigDecimal("1.0"))),
						null, ScorerStrategy.ALL_OR_NOTHING));

		assertEquals(2, response.options().size());
		assertEquals("B", response.options().get(1).text());
		assertEquals(ScorerStrategy.ALL_OR_NOTHING, response.scorerStrategy());
		verify(auditService).log(eq("POOL_QUESTION_ADD"), anyString());
		verify(productWrites).writeQuestion(eq(quizId), any(QuizQuestion.class));
	}

	@Test
	void addOrderQuestionKeepsTheStoredOptionOrder() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		QuestionResponse response = service.addQuestion(quizId, new QuestionCreateRequest("Put in order",
				QuizQuestionType.ORDER, List.of(new QuestionOption("C", new BigDecimal("1.0")),
						new QuestionOption("A", new BigDecimal("1.0")), new QuestionOption("B", new BigDecimal("1.0"))),
				null, ScorerStrategy.PARTIAL_CREDIT));

		assertEquals(List.of("C", "A", "B"), response.options().stream().map(o -> o.text()).toList());
	}

	@Test
	void addOrderQuestionRequiresAtLeastTwoItems() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class,
				() -> service.addQuestion(quizId, new QuestionCreateRequest("Put in order", QuizQuestionType.ORDER,
						List.of(new QuestionOption("A", new BigDecimal("1.0"))), null, ScorerStrategy.PARTIAL_CREDIT)));
	}

	@Test
	void addOrderQuestionRejectsBestPickStrategy() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class,
				() -> service.addQuestion(quizId,
						new QuestionCreateRequest("Put in order", QuizQuestionType.ORDER,
								List.of(new QuestionOption("A", new BigDecimal("1.0")),
										new QuestionOption("B", new BigDecimal("1.0"))),
								null, ScorerStrategy.BEST_PICK)));
	}

	@Test
	void addOrderQuestionIgnoresWeightsForAllOrNothing() {
		// Weights are meaningless for ORDER (the whole sequence is the key), so a zero
		// weight must not trip the "needs a 1.0 item" ALL_OR_NOTHING rule.
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		QuestionResponse response = service.addQuestion(quizId,
				new QuestionCreateRequest("Put in order", QuizQuestionType.ORDER, List
					.of(new QuestionOption("A", new BigDecimal("0.0")), new QuestionOption("B", new BigDecimal("0.0"))),
						null, ScorerStrategy.ALL_OR_NOTHING));

		assertEquals(QuizQuestionType.ORDER, response.type());
	}

	@Test
	void addMatchQuestionStoresThePairsAndSurfacesThem() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());
		QuizQuestion saved = new QuizQuestion();
		saved.setId(question22);
		saved.setQuizId(quizId);
		saved.setPrompt("Match capitals");
		saved.setOptions("[{\"left\":\"France\",\"right\":\"Paris\"},{\"left\":\"Italy\",\"right\":\"Rome\"}]");
		saved.setScorerStrategy(ScorerStrategy.PARTIAL_CREDIT);

		QuestionResponse response = service.addQuestion(quizId,
				new QuestionCreateRequest("Match capitals", QuizQuestionType.MATCH, null,
						List.of(new MatchPair("France", "Paris"), new MatchPair("Italy", "Rome")),
						ScorerStrategy.PARTIAL_CREDIT));

		assertEquals(2, response.matchPairs().size());
		assertEquals("Paris", response.matchPairs().get(0).right());
		assertEquals(ScorerStrategy.PARTIAL_CREDIT, response.scorerStrategy());
	}

	@Test
	void addMatchQuestionRequiresAtLeastTwoPairs() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class, () -> service.addQuestion(quizId, new QuestionCreateRequest("Match",
				QuizQuestionType.MATCH, null, List.of(new MatchPair("A", "B")), ScorerStrategy.PARTIAL_CREDIT)));
	}

	@Test
	void addMatchQuestionRejectsRepeatedItemsWithinASet() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class,
				() -> service.addQuestion(quizId, new QuestionCreateRequest("Match", QuizQuestionType.MATCH, null,
						List.of(new MatchPair("A", "B"), new MatchPair("A", "C")), ScorerStrategy.PARTIAL_CREDIT)));
	}

	@Test
	void addMatchQuestionRejectsBestPickStrategy() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class,
				() -> service.addQuestion(quizId, new QuestionCreateRequest("Match", QuizQuestionType.MATCH, null,
						List.of(new MatchPair("A", "B"), new MatchPair("C", "D")), ScorerStrategy.BEST_PICK)));
	}

	@Test
	void addSortQuestionStoresThePairsAndSurfacesThem() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());
		QuizQuestion saved = new QuizQuestion();
		saved.setId(question23);
		saved.setQuizId(quizId);
		saved.setPrompt("Sort the animals");
		saved.setOptions(
				"[{\"left\":\"cat\",\"right\":\"mammals\"},{\"left\":\"dog\",\"right\":\"mammals\"},{\"left\":\"koi\",\"right\":\"fish\"}]");
		saved.setScorerStrategy(ScorerStrategy.PARTIAL_CREDIT);

		QuestionResponse response = service.addQuestion(quizId,
				new QuestionCreateRequest(
						"Sort the animals", QuizQuestionType.SORT, null, List.of(new MatchPair("cat", "mammals"),
								new MatchPair("dog", "mammals"), new MatchPair("koi", "fish")),
						ScorerStrategy.PARTIAL_CREDIT));

		assertEquals(3, response.matchPairs().size());
		assertEquals("mammals", response.matchPairs().get(1).right());
		assertEquals(ScorerStrategy.PARTIAL_CREDIT, response.scorerStrategy());
	}

	@Test
	void addSortQuestionAllowsSeveralCardsInOneArea() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		// Two cards share the "mammals" area: duplicate areas are the normal shape of a
		// SORT key (a second area keeps it a real sorting question).
		QuestionResponse response = service.addQuestion(quizId,
				new QuestionCreateRequest(
						"Sort", QuizQuestionType.SORT, null, List.of(new MatchPair("cat", "mammals"),
								new MatchPair("dog", "mammals"), new MatchPair("koi", "fish")),
						ScorerStrategy.PARTIAL_CREDIT));
		assertEquals(3, response.matchPairs().size());
	}

	@Test
	void addSortQuestionRequiresAtLeastTwoCards() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class, () -> service.addQuestion(quizId, new QuestionCreateRequest("Sort",
				QuizQuestionType.SORT, null, List.of(new MatchPair("A", "B")), ScorerStrategy.PARTIAL_CREDIT)));
	}

	@Test
	void addSortQuestionRejectsRepeatedCards() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class,
				() -> service.addQuestion(quizId, new QuestionCreateRequest("Sort", QuizQuestionType.SORT, null,
						List.of(new MatchPair("A", "B"), new MatchPair("A", "C")), ScorerStrategy.PARTIAL_CREDIT)));
	}

	@Test
	void addSortQuestionRequiresAtLeastTwoDistinctAreas() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class,
				() -> service.addQuestion(quizId, new QuestionCreateRequest("Sort", QuizQuestionType.SORT, null,
						List.of(new MatchPair("A", "B"), new MatchPair("C", "B")), ScorerStrategy.PARTIAL_CREDIT)));
	}

	@Test
	void addSortQuestionRejectsBestPickStrategy() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());

		assertThrows(BadRequestException.class,
				() -> service.addQuestion(quizId, new QuestionCreateRequest("Sort", QuizQuestionType.SORT, null,
						List.of(new MatchPair("A", "B"), new MatchPair("C", "D")), ScorerStrategy.BEST_PICK)));
	}

	@Test
	void updateQuestionRepointsTheTouchedQuizProduct() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());
		QuizQuestion existing = new QuizQuestion();
		existing.setId(questionId);
		existing.setQuizId(quizId);
		existing.setPrompt("What is X?");
		existing.setType(QuizQuestionType.CHOICE);
		existing.setOptions("[{\"text\":\"A\",\"score\":0.0},{\"text\":\"B\",\"score\":1.0}]");
		existing.setScorerStrategy(ScorerStrategy.ALL_OR_NOTHING);
		when(productSource.questionById(questionId)).thenReturn(existing);

		// A prompt-only update (options omitted) keeps the two CHOICE options valid.
		service.updateQuestion(questionId,
				new com.homework.dto.quiz.QuestionUpdateRequest("What is Y?", null, null, null, null));

		verify(productWrites).writeQuestion(eq(quizId), any(QuizQuestion.class));
	}

	@Test
	void deleteQuestionRemovesTheProductRowAndRecomputesTheQuiz() {
		authenticate();
		when(productSource.quizById(quizId)).thenReturn(new Quiz());
		QuizQuestion existing = new QuizQuestion();
		existing.setId(questionId);
		existing.setQuizId(quizId);
		when(productSource.questionById(questionId)).thenReturn(existing);

		service.deleteQuestion(questionId);

		verify(productWrites).deleteQuestionRow(quizId, questionId);
	}

}

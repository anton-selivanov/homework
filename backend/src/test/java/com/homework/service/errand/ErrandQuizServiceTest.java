package com.homework.service.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.quiz.QuestionTakeResponse;
import com.homework.dto.quiz.QuizLinkRequest;
import com.homework.dto.quiz.QuizSubmitRequest;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.product.ProductSource;
import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.quiz.QuizLookup;
import com.homework.service.quiz.ScoringService;
import com.homework.service.record.SubmitRecorder;
import com.homework.service.assignment.AssignmentWrites;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the QUIZ errand operations: linking requires the QUIZ kind and an existing
 * quiz, submitting scores each question, and — critically — the question view never leaks
 * a question's scored answer-key weights.
 */
class ErrandQuizServiceTest {

	private final UUID errandId = UUID.randomUUID();

	private final UUID quizId = UUID.randomUUID();

	private final UUID questionId = UUID.randomUUID();

	private final UUID subjectA = UUID.randomUUID();

	private final UUID subjectB = UUID.randomUUID();

	private ErrandSource errandSource;

	private ProductSource productSource;

	private SubjectAccess subjectAccess;

	private ScoringService scoringService;

	private SubmitRecorder submitRecorder;

	private ErrandQuizService quizService;

	@BeforeEach
	void setUp() {
		errandSource = mock(ErrandSource.class);
		productSource = mock(ProductSource.class);
		subjectAccess = mock(SubjectAccess.class);
		scoringService = mock(ScoringService.class);
		submitRecorder = mock(SubmitRecorder.class);
		ErrandLookup lookup = new ErrandLookup(errandSource, subjectAccess);
		QuizLookup quizLookup = new QuizLookup(productSource, subjectAccess);
		quizService = new ErrandQuizService(lookup, mock(ErrandEnricher.class), quizLookup, productSource,
				scoringService, new ObjectMapper(), mock(AuditService.class), mock(ReportService.class), submitRecorder,
				mock(AssignmentWrites.class));
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private void authenticateAs(long id, String role) {
		User user = new User();
		user.setId(id);
		user.setRole(Role.valueOf(role));
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null,
				List.of(new SimpleGrantedAuthority("ROLE_" + role)));
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private Errand quizOwnedBy7AssignedTo9() {
		Errand e = new Errand();
		e.setId(errandId);
		e.setKind(ErrandKind.QUIZ);
		e.setAuthorId(7L);
		e.setAssigneeId(9L);
		e.setQuizId(quizId);
		return e;
	}

	private Errand quizOwnedBy7() {
		Errand e = new Errand();
		e.setId(errandId);
		e.setKind(ErrandKind.QUIZ);
		e.setAuthorId(7L);
		e.setQuizId(quizId);
		return e;
	}

	@Test
	void linkQuizRejectsANonQuizErrand() {
		authenticateAs(7L, "EDITOR");
		Errand simple = new Errand();
		simple.setId(errandId);
		simple.setKind(ErrandKind.SIMPLE);
		simple.setAuthorId(7L);
		when(errandSource.byId(errandId)).thenReturn(simple);

		assertThrows(BadRequestException.class,
				() -> quizService.linkQuiz(errandId, new QuizLinkRequest(quizId, null)));
	}

	@Test
	void linkQuizRejectsAMissingQuiz() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		when(productSource.quizById(quizId)).thenThrow(new ResourceNotFoundException("Quiz not found"));

		assertThrows(ResourceNotFoundException.class,
				() -> quizService.linkQuiz(errandId, new QuizLinkRequest(quizId, null)));
	}

	@Test
	void linkQuizPointsTheErrandAtTheQuiz() {
		authenticateAs(7L, "EDITOR");
		Errand errand = quizOwnedBy7();
		when(errandSource.byId(errandId)).thenReturn(errand);
		Quiz quiz = new Quiz();
		quiz.setId(quizId);
		when(productSource.quizById(quizId)).thenReturn(quiz);

		quizService.linkQuiz(errandId, new QuizLinkRequest(quizId, true));

		assertEquals(quizId, errand.getQuizId());
		assertEquals(Boolean.TRUE, errand.getQuizShuffle());
	}

	@Test
	void linkQuizRejectsADifferentSubject() {
		authenticateAs(7L, "EDITOR");
		Errand errand = quizOwnedBy7();
		errand.setSubjectId(subjectA);
		when(errandSource.byId(errandId)).thenReturn(errand);
		Quiz quiz = new Quiz();
		quiz.setId(quizId);
		quiz.setSubjectId(subjectB);
		when(productSource.quizById(quizId)).thenReturn(quiz);

		assertThrows(BadRequestException.class,
				() -> quizService.linkQuiz(errandId, new QuizLinkRequest(quizId, true)));
	}

	@Test
	void linkQuizAllowsASameSubjectQuiz() {
		authenticateAs(7L, "EDITOR");
		Errand errand = quizOwnedBy7();
		errand.setSubjectId(subjectA);
		when(errandSource.byId(errandId)).thenReturn(errand);
		Quiz quiz = new Quiz();
		quiz.setId(quizId);
		quiz.setSubjectId(subjectA);
		when(productSource.quizById(quizId)).thenReturn(quiz);

		quizService.linkQuiz(errandId, new QuizLinkRequest(quizId, true));

		assertEquals(quizId, errand.getQuizId());
	}

	@Test
	void linkQuizDeniedForSealedAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class,
				() -> quizService.linkQuiz(errandId, new QuizLinkRequest(quizId, null)));
	}

	@Test
	void submitQuizRequiresALinkedQuiz() {
		authenticateAs(7L, "EDITOR");
		Errand errand = quizOwnedBy7();
		errand.setQuizId(null);
		when(errandSource.byId(errandId)).thenReturn(errand);

		assertThrows(BadRequestException.class, () -> quizService.submitQuiz(errandId,
				new QuizSubmitRequest(List.of(new QuizSubmitRequest.Answer(questionId, "B")))));

		// No submission was saved, so no ball-lifecycle rows are recorded either.
		verify(submitRecorder, never()).recordQuizTake(any(UUID.class), anyLong(), any(UUID.class), any(), anyMap(),
				anyDouble(), anyInt(), any(Instant.class));
	}

	@Test
	void submitQuizScoresEachQuestionAndRecordsTheAverage() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.CHOICE);
		q.setPrompt("Pick one");
		when(productSource.questionsByIds(java.util.Set.of(questionId))).thenReturn(List.of(q));
		when(scoringService.score(eq(q), anyString())).thenReturn(1.0);

		quizService.submitQuiz(errandId, new QuizSubmitRequest(List.of(new QuizSubmitRequest.Answer(questionId, "B"))));

		// One question, full marks → score 1.0 over total 1, the doer is the (null)
		// assignee, and the quiz id rides on the take.
		verify(submitRecorder).recordQuizTake(eq(errandId), isNull(), eq(quizId),
				eq(List.of(new SubmitRecorder.SubmittedAnswer(questionId, "B"))), eq(Map.of(questionId, "Pick one")),
				eq(1.0), eq(1), any(Instant.class));
	}

	@Test
	void submitQuizRecordsAnswerProductsAndASubmissionRecord() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7AssignedTo9());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.CHOICE);
		q.setPrompt("Name the capital of France");
		when(productSource.questionsByIds(java.util.Set.of(questionId))).thenReturn(List.of(q));
		when(scoringService.score(eq(q), anyString())).thenReturn(1.0);

		quizService.submitQuiz(errandId,
				new QuizSubmitRequest(List.of(new QuizSubmitRequest.Answer(questionId, "Paris"))));

		// The response lands as the assignee's product + record (step 3.4): the
		// maps resolve the references, and the take keeps the doer on the person edge.
		verify(submitRecorder).recordQuizTake(eq(errandId), eq(9L), eq(quizId),
				eq(List.of(new SubmitRecorder.SubmittedAnswer(questionId, "Paris"))),
				eq(Map.of(questionId, "Name the capital of France")), eq(1.0), eq(1), any(Instant.class));
	}

	@Test
	void submitQuizRecordsAnUnansweredQuestionAsAValueLessAnswer() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.TEXT);
		q.setPrompt("Explain why");
		when(productSource.questionsByIds(java.util.Set.of(questionId))).thenReturn(List.of(q));

		quizService.submitQuiz(errandId,
				new QuizSubmitRequest(List.of(new QuizSubmitRequest.Answer(questionId, null))));

		// A missing value stays null — the answer product is still appended
		// (an empty answer is a valid row), the score is zero.
		verify(submitRecorder).recordQuizTake(eq(errandId), isNull(), eq(quizId),
				eq(List.of(new SubmitRecorder.SubmittedAnswer(questionId, null))),
				eq(Map.of(questionId, "Explain why")), eq(0.0), eq(1), any(Instant.class));
	}

	@Test
	void takeQuestionsExposesOnlyChoiceOptionTexts() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.CHOICE);
		q.setOptions("[{\"text\":\"A\",\"score\":0.0},{\"text\":\"B\",\"score\":1.0}]");
		when(productSource.questionsOfQuiz(quizId)).thenReturn(List.of(q));

		List<QuestionTakeResponse> questions = quizService.takeQuestions(errandId);

		assertEquals(1, questions.size());
		assertEquals(questionId, questions.get(0).id());
		assertEquals(QuizQuestionType.CHOICE, questions.get(0).type());
		assertEquals(List.of("A", "B"), questions.get(0).options());
	}

	@Test
	void takeQuestionsWithholdsTextKeywords() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.TEXT);
		q.setOptions("[{\"text\":\"capital\",\"score\":1.0}]");
		when(productSource.questionsOfQuiz(quizId)).thenReturn(List.of(q));

		List<QuestionTakeResponse> questions = quizService.takeQuestions(errandId);

		assertEquals(List.of(), questions.get(0).options());
	}

	@Test
	void takeQuestionsShufflesOrderItemsAwayFromTheStoredOrder() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.ORDER);
		q.setOptions("[{\"text\":\"A\",\"score\":1.0},{\"text\":\"B\",\"score\":1.0},{\"text\":\"C\",\"score\":1.0},"
				+ "{\"text\":\"D\",\"score\":1.0}]");
		when(productSource.questionsOfQuiz(quizId)).thenReturn(List.of(q));

		for (int i = 0; i < 100; i++) {
			List<QuestionTakeResponse> questions = quizService.takeQuestions(errandId);
			List<String> options = questions.get(0).options();
			// same items, presented in some order...
			assertEquals(List.of("A", "B", "C", "D"), options.stream().sorted().toList());
			// ...but never the stored (correct) order.
			assertNotEquals(List.of("A", "B", "C", "D"), options);
		}
	}

	@Test
	void takeQuestionsWithTwoOrderItemsAlwaysPresentsTheOppositeOrder() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.ORDER);
		q.setOptions("[{\"text\":\"A\",\"score\":1.0},{\"text\":\"B\",\"score\":1.0}]");
		when(productSource.questionsOfQuiz(quizId)).thenReturn(List.of(q));

		for (int i = 0; i < 10; i++) {
			assertEquals(List.of("B", "A"), quizService.takeQuestions(errandId).get(0).options());
		}
	}

	@Test
	void takeQuestionsPresentsMatchSetsShuffledWithTheSplitKept() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.MATCH);
		q.setOptions("[{\"left\":\"A1\",\"right\":\"B1\"},{\"left\":\"A2\",\"right\":\"B2\"},"
				+ "{\"left\":\"A3\",\"right\":\"B3\"},{\"left\":\"A4\",\"right\":\"B4\"}]");
		when(productSource.questionsOfQuiz(quizId)).thenReturn(List.of(q));

		Set<String> lefts = Set.of("A1", "A2", "A3", "A4");
		Set<String> rights = Set.of("B1", "B2", "B3", "B4");
		for (int i = 0; i < 100; i++) {
			List<String> options = quizService.takeQuestions(errandId).get(0).options();
			// The same 2N items, split into the LEFT half (first N) and RIGHT half (last
			// N)...
			assertEquals(8, options.size());
			assertEquals(lefts, new HashSet<>(options.subList(0, 4)));
			assertEquals(rights, new HashSet<>(options.subList(4, 8)));
			// ...and each half never presented in its stored order.
			assertNotEquals(List.of("A1", "A2", "A3", "A4"), options.subList(0, 4));
			assertNotEquals(List.of("B1", "B2", "B3", "B4"), options.subList(4, 8));
		}
	}

	@Test
	void takeQuestionsPresentsSortCardsAndDeduplicatedAreasShuffled() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7());
		QuizQuestion q = new QuizQuestion();
		q.setId(questionId);
		q.setType(QuizQuestionType.SORT);
		// Two cards share the "mammals" area: the bins must list it only once.
		q.setOptions(
				"[{\"left\":\"cat\",\"right\":\"mammals\"},{\"left\":\"dog\",\"right\":\"mammals\"},{\"left\":\"koi\",\"right\":\"fish\"}]");
		when(productSource.questionsOfQuiz(quizId)).thenReturn(List.of(q));

		Set<String> cards = Set.of("cat", "dog", "koi");
		Set<String> areas = Set.of("mammals", "fish");
		for (int i = 0; i < 100; i++) {
			List<QuestionTakeResponse> questions = quizService.takeQuestions(errandId);
			List<String> options = questions.get(0).options();
			List<String> bins = questions.get(0).bins();
			// The cards in `options`...
			assertEquals(3, options.size());
			assertEquals(cards, new HashSet<>(options));
			// ...and the deduplicated areas in `bins`...
			assertEquals(2, bins.size());
			assertEquals(areas, new HashSet<>(bins));
			// ...each shuffled away from their stored order (the pairing is the key).
			assertNotEquals(List.of("cat", "dog", "koi"), options);
			assertNotEquals(List.of("mammals", "fish"), bins);
		}
	}

}

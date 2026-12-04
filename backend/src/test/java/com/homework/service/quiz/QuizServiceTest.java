package com.homework.service.quiz;

import com.homework.dto.quiz.QuizCreateRequest;
import com.homework.carrier.Errand;
import com.homework.carrier.Quiz;
import com.homework.carrier.Role;
import com.homework.carrier.Subject;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.service.assignment.ErrandSource;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.subject.SubjectLookup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Verifies quiz invariants: deleting an in-use quiz is rejected so an errand never loses
 * its quiz, and creating one validates the subject. The bank is product-primary (refactor
 * plan step 6.1, slice 15): the rows live in {@code product}, new ids come from the
 * {@code quiz_id_seq} sequence.
 */
class QuizServiceTest {

	private ErrandSource errandSource;

	private AuditService auditService;

	private SubjectAccess subjectAccess;

	private ProductSource productSource;

	private ProductWrites productWrites;

	private QuizService service;

	private static final UUID errand900 = UUID.randomUUID();

	private static final UUID quiz3 = UUID.randomUUID();

	private static final UUID subject42 = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		errandSource = mock(ErrandSource.class);
		auditService = mock(AuditService.class);
		subjectAccess = mock(SubjectAccess.class);
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		service = new QuizService(errandSource, auditService, new SubjectLookup(productSource), subjectAccess,
				productSource, productWrites);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private void authenticate() {
		User user = new User();
		user.setId(7L);
		user.setRole(Role.EDITOR);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null,
				List.of(new SimpleGrantedAuthority("ROLE_EDITOR")));
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private Errand errandLinkedToQuiz(UUID quizId) {
		Errand e = new Errand();
		e.setId(errand900);
		e.setQuizId(quizId);
		return e;
	}

	@Test
	void createQuizPersistsTitleAndAudits() {
		authenticate();
		when(productWrites.nextQuizId()).thenReturn(quiz3);
		when(productSource.subjectById(subject42)).thenReturn(new Subject());

		var response = service.createQuiz(new QuizCreateRequest("Biology bank", subject42));

		assertEquals("Biology bank", response.title());
		verify(auditService).log(eq("POOL_CREATE"), anyString());
		verify(productWrites).writeQuiz(any(Quiz.class));
	}

	@Test
	void createQuizRejectsUnknownSubject() {
		authenticate();
		when(productSource.subjectById(subject42))
			.thenThrow(new ResourceNotFoundException("Subject not found with id: 42"));
		assertThrows(ResourceNotFoundException.class, () -> service.createQuiz(new QuizCreateRequest("x", subject42)));
		verifyNoInteractions(productWrites);
	}

	@Test
	void deleteQuizRefusesWhenLinkedToAnErrand() {
		authenticate();
		when(productSource.quizById(quiz3)).thenReturn(new Quiz());
		when(errandSource.all()).thenReturn(List.of(errandLinkedToQuiz(quiz3)));

		assertThrows(BadRequestException.class, () -> service.deleteQuiz(quiz3));
		verify(productWrites, never()).deleteQuizRow(quiz3);
	}

	@Test
	void deleteQuizRemovesItsQuestionsWhenUnused() {
		authenticate();
		when(productSource.quizById(quiz3)).thenReturn(new Quiz());
		when(errandSource.all()).thenReturn(List.of());

		service.deleteQuiz(quiz3);

		verify(productWrites).deleteQuizRow(quiz3);
		verify(auditService).log(eq("POOL_DELETE"), anyString());
	}

	@Test
	void updateQuizRepointsTheProductRow() {
		authenticate();
		Quiz existing = new Quiz();
		existing.setId(quiz3);
		existing.setTitle("Biology bank");
		existing.setSubjectId(subject42);
		when(productSource.quizById(quiz3)).thenReturn(existing);
		when(productSource.questionCountForQuiz(quiz3)).thenReturn(0);

		service.updateQuiz(quiz3, new com.homework.dto.quiz.QuizUpdateRequest("Renamed", null));

		verify(productWrites).writeQuiz(existing);
	}

}

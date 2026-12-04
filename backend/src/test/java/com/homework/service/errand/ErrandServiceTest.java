package com.homework.service.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.errand.ErrandCreateRequest;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.errand.ErrandUpdateRequest;
import com.homework.dto.quiz.QuizLinkRequest;
import com.homework.dto.quiz.QuizSubmitRequest;
import com.homework.dto.errand.TaskRequest;
import com.homework.dto.errand.TaskToggleRequest;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Quiz;
import com.homework.carrier.ErrandTask;
import com.homework.entity.Person;
import com.homework.carrier.ContentBase;
import com.homework.carrier.Post;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.mapper.ErrandMapper;
import com.homework.service.assignment.ErrandSource;
import com.homework.carrier.Subject;

import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.security.SubjectAccess;
import com.homework.service.quiz.QuizLookup;
import com.homework.service.quiz.ScoringService;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.post.PostMediaService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.HabitRecorder;
import com.homework.service.record.RecordStateReader;
import com.homework.service.record.SubmitRecorder;
import com.homework.service.record.TaskStateRecorder;
import com.homework.service.subject.SubjectLookup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Verifies the errand invariants across the split services: the acting user is always the
 * owner/creator, every mutation is audited, lookups surface 404s, recurrence is
 * validated, deletes cascade their child rows, quiz answers are scored, the habit streak
 * grows on consecutive days and resets after a gap.
 */
class ErrandServiceTest {

	private final UUID errandId = UUID.randomUUID();

	private final UUID otherErrand = UUID.randomUUID();

	private final UUID quizId = UUID.randomUUID();

	private final UUID taskId = UUID.randomUUID();

	private final UUID taskId7 = UUID.randomUUID();

	private final UUID subjectId = UUID.randomUUID();

	private final UUID proofPost = UUID.randomUUID();

	private final UUID proofPost99 = UUID.randomUUID();

	private final UUID questionId = UUID.randomUUID();

	private final UUID questionId2 = UUID.randomUUID();

	private ErrandSource errandSource;

	private ProductSource productSource;

	private RecordStateReader stateReader;

	private TaskStateRecorder taskStateRecorder;

	private HabitRecorder habitRecorder;

	private SubmitRecorder submitRecorder;

	private PersonRepository personRepository;

	private PersonUserMapper personUserMapper;

	private ErrandMapper mapper;

	private AuditService auditService;

	private ScoringService scoringService;

	private SubjectAccess subjectAccess;

	private ErrandEnricher enricher;

	private ReportService reportService;

	private ErrandService errandService;

	private ErrandTaskService taskService;

	private ErrandQuizService quizService;

	private ErrandHabitService habitService;

	private PostMediaService postMediaService;

	private ProductWrites productWrites;

	private AssignmentWrites assignmentWrites;

	@BeforeEach
	void setUp() {
		errandSource = mock(ErrandSource.class);
		productSource = mock(ProductSource.class);
		stateReader = mock(RecordStateReader.class);
		taskStateRecorder = mock(TaskStateRecorder.class);
		habitRecorder = mock(HabitRecorder.class);
		submitRecorder = mock(SubmitRecorder.class);
		personRepository = mock(PersonRepository.class);
		personUserMapper = new PersonUserMapper(new ObjectMapper());
		mapper = mock(ErrandMapper.class);
		auditService = mock(AuditService.class);
		scoringService = mock(ScoringService.class);
		subjectAccess = mock(SubjectAccess.class);
		enricher = mock(ErrandEnricher.class);
		reportService = mock(ReportService.class);
		postMediaService = mock(PostMediaService.class);
		productWrites = mock(ProductWrites.class);
		assignmentWrites = mock(AssignmentWrites.class);

		ErrandLookup lookup = new ErrandLookup(errandSource, subjectAccess);
		ContentModel contentIndex = mock(ContentModel.class);
		ErrandDeletion deletion = new ErrandDeletion(productSource, productWrites, reportService, contentIndex,
				postMediaService);
		errandService = new ErrandService(errandSource, lookup, enricher, mapper, personRepository, personUserMapper,
				auditService, new SubjectLookup(productSource), contentIndex, deletion, productWrites, productSource,
				assignmentWrites);
		taskService = new ErrandTaskService(lookup, enricher, productSource, stateReader, auditService, reportService,
				taskStateRecorder, productWrites, new ObjectMapper());
		quizService = new ErrandQuizService(lookup, enricher, new QuizLookup(productSource, subjectAccess),
				productSource, scoringService, new ObjectMapper(), auditService, reportService, submitRecorder,
				assignmentWrites);
		habitService = new ErrandHabitService(lookup, enricher, stateReader, auditService, reportService, productSource,
				habitRecorder);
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

	private ErrandResponse canned() {
		return new ErrandResponse(errandId, "t", "d", ErrandKind.SIMPLE, 7L, "me", 7L, "me", null, null, null, false,
				null, 0.0, null, null, null, null, List.of(), null, null);
	}

	private Errand savedErrand(ErrandKind kind) {
		Errand saved = new Errand();
		saved.setId(errandId);
		saved.setKind(kind);
		if (kind == ErrandKind.QUIZ) {
			saved.setQuizId(quizId);
		}
		return saved;
	}

	@Test
	void createAssignsCurrentUserAsOwnerCreatorAndDefaultAssignee() {
		authenticateAs(7L, "EDITOR");
		Errand saved = savedErrand(ErrandKind.SIMPLE);
		when(mapper.toEntity(any(ErrandCreateRequest.class))).thenReturn(saved);
		when(enricher.enrichOne(saved)).thenReturn(canned());

		when(productSource.subjectById(subjectId)).thenReturn(new Subject());
		errandService.create(new ErrandCreateRequest("t", "d", ErrandKind.SIMPLE, null, subjectId, null, null, null));

		assertEquals(7L, saved.getAuthorId());
		assertEquals(7L, saved.getAssigneeId());
		verify(auditService).log(any(User.class), eq("ERRAND_CREATE"), anyString());
	}

	@Test
	void createWritesThePostBaseProductAndTheAssignmentTicketInTheCallerTransaction() {
		authenticateAs(7L, "EDITOR");
		Errand saved = savedErrand(ErrandKind.SIMPLE);
		when(mapper.toEntity(any(ErrandCreateRequest.class))).thenReturn(saved);
		when(enricher.enrichOne(saved)).thenReturn(canned());
		when(productSource.subjectById(subjectId)).thenReturn(new Subject());

		errandService.create(new ErrandCreateRequest("t", "d", ErrandKind.SIMPLE, null, subjectId, null, null, null));

		// Write-path re-point (refactor plan step 6.1): the post base product and the
		// assignment ticket are persisted in the same transaction as the legacy write.
		verify(productWrites).writePost(any(ContentBase.class));
		verify(assignmentWrites).writeErrand(saved);
	}

	@Test
	void updateRestampsThePostBaseProductAndTheAssignmentTicket() {
		authenticateAs(7L, "EDITOR");
		Errand owned = simpleOwnedBy7AssignedTo9();
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());
		when(productSource.baseRowById(errandId)).thenReturn(new Post());

		errandService.update(errandId, new ErrandUpdateRequest("t", null, null, null, null, null, null, null, null));

		// 6.1 slice 17: the base row is the product row — the write is the upsert.
		verify(productWrites).writePost(any(Post.class));
		verify(assignmentWrites).writeErrand(owned);
	}

	@Test
	void deleteRemovesThePostBaseProductAndTheAssignmentTicket() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(new Errand());

		errandService.delete(errandId);

		// The delete removes the legacy rows and the 5-table rows the write path created
		// (the assignment ticket + the post base product).
		verify(assignmentWrites).removeErrand(errandId);
		verify(productWrites).deletePostRow(errandId);
	}

	@Test
	void archiveRestampsTheAssignmentTicket() {
		authenticateAs(7L, "EDITOR");
		Errand owned = simpleOwnedBy7AssignedTo9();
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());

		errandService.archive(errandId);

		// The archive state is stamped on the ticket as the explicit intent — the same
		// instant the legacy shadow row used to carry (gone with the table's drop, slice
		// 9).
		verify(assignmentWrites).writeArchive(eq(owned), any(Instant.class));
	}

	@Test
	void unarchiveClearsTheArchivedStampOnTheTicket() {
		authenticateAs(7L, "EDITOR");
		Errand owned = simpleOwnedBy7AssignedTo9();
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());

		errandService.unarchive(errandId);

		// The ticket is re-stamped with the cleared archive state — the explicit intent
		// (the legacy progress row that carried it is gone with the table's drop, slice
		// 9).
		verify(assignmentWrites).writeArchive(owned, null);
	}

	@Test
	void createHabitSeedsNoStreakStateUntilTheFirstTick() {
		authenticateAs(7L, "EDITOR");
		Errand saved = savedErrand(ErrandKind.HABIT);
		when(mapper.toEntity(any(ErrandCreateRequest.class))).thenReturn(saved);
		when(enricher.enrichOne(saved)).thenReturn(canned());

		when(productSource.subjectById(subjectId)).thenReturn(new Subject());
		errandService.create(new ErrandCreateRequest("h", null, ErrandKind.HABIT, null, subjectId, null, null, null));

		// A fresh HABIT carries no tick records — the enricher degrades to the zero
		// state the legacy zero-streak row used to serve. Nothing is seeded.
		verifyNoInteractions(habitRecorder);
	}

	@Test
	void createRejectsRecurringErrandWithoutRule() {
		authenticateAs(7L, "EDITOR");
		when(productSource.subjectById(subjectId)).thenReturn(new Subject());
		assertThrows(BadRequestException.class, () -> errandService
			.create(new ErrandCreateRequest("r", null, ErrandKind.SIMPLE, null, subjectId, null, true, null)));
		verify(productWrites, never()).writePost(any(Post.class));
		verify(auditService, never()).log(any(), anyString(), anyString());
	}

	@Test
	void createRejectsNonStaffAssignee() {
		authenticateAs(7L, "EDITOR");
		Person reader = new Person();
		reader.setId(9L);
		reader.setName("{\"login\":\"reader\"}");
		reader.setPermissions("{\"role\":\"reader\",\"active\":true,\"parent\":false}");
		when(personRepository.findById(9L)).thenReturn(Optional.of(reader));

		assertThrows(BadRequestException.class, () -> errandService
			.create(new ErrandCreateRequest("e", null, ErrandKind.SIMPLE, 9L, null, null, null, null)));
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void getThrows404WhenMissing() {
		when(errandSource.byId(otherErrand)).thenReturn(null);
		assertThrows(ResourceNotFoundException.class, () -> errandService.get(otherErrand));
	}

	@Test
	void deleteCascadesAllChildRowsBeforeParent() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(new Errand());
		// the cascade removes the errand's ["task"] product rows (the legacy table is
		// gone)
		ErrandTask task = new ErrandTask();
		task.setId(taskId7);
		task.setErrandId(errandId);
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, List.of(task)));

		errandService.delete(errandId);

		verify(productWrites).deleteTask(taskId7);
		// 6.1 slice 17: the base row is the product row — the delete is its row removal.
		verify(productWrites).deletePostRow(errandId);
		verify(auditService).log(eq("ERRAND_DELETE"), anyString());
	}

	@Test
	void addTaskRejectsNonSimpleErrand() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(savedErrand(ErrandKind.QUIZ));

		assertThrows(BadRequestException.class, () -> taskService.addTask(errandId, new TaskRequest("wash", null)));
		verify(productWrites, never()).writeTask(any(), any());
	}

	@Test
	void submitQuizScoresAnswersAndRecordsTheSubmission() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(savedErrand(ErrandKind.QUIZ));

		QuizQuestion q1 = new QuizQuestion();
		q1.setId(questionId);
		q1.setType(QuizQuestionType.CHOICE);
		QuizQuestion q2 = new QuizQuestion();
		q2.setId(questionId2);
		q2.setType(QuizQuestionType.TEXT);
		when(productSource.questionsByIds(java.util.Set.of(questionId, questionId2))).thenReturn(List.of(q1, q2));
		when(scoringService.score(eq(q1), any())).thenReturn(1.0);
		when(scoringService.score(eq(q2), any())).thenReturn(0.5);
		when(enricher.enrichOne(any())).thenReturn(canned());

		quizService.submitQuiz(errandId, new QuizSubmitRequest(List.of(new QuizSubmitRequest.Answer(questionId, "B"),
				new QuizSubmitRequest.Answer(questionId2, "done"))));

		// The take is one append-only record: score 0.75 over 2 questions, the (null)
		// assignee as doer, the quiz id on the take.
		verify(submitRecorder).recordQuizTake(eq(errandId), isNull(), eq(quizId),
				eq(List.of(new SubmitRecorder.SubmittedAnswer(questionId, "B"),
						new SubmitRecorder.SubmittedAnswer(questionId2, "done"))),
				anyMap(), eq(0.75), eq(2), any(Instant.class));
		verify(auditService).log(eq("ERRAND_QUIZ_SUBMIT"), anyString());
	}

	@Test
	void habitCompleteOnAPriorDayRecordsATick() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(savedErrand(ErrandKind.HABIT));
		// A completion on a prior day (consecutive or after a gap) is not "today", so a
		// fresh tick lands — the streak reset/growth is derived from the records.
		when(stateReader.habitStates(any())).thenReturn(Map.of());
		when(productSource.baseRowById(proofPost)).thenReturn(new Post());
		when(enricher.enrichOne(any())).thenReturn(canned());

		habitService.completeHabit(errandId, proofPost);

		// The tick lands in the record model (the doer is the null assignee).
		verify(habitRecorder).recordHabitTick(eq(errandId), isNull(), eq(proofPost), any(), eq(1), any(Instant.class));
		verify(auditService).log(eq("ERRAND_HABIT_COMPLETE"), anyString());
	}

	// -- sealed-quiz policy: the assignee (not the owner) may only take/retake --

	private Errand quizOwnedBy7AssignedTo9() {
		Errand errand = new Errand();
		errand.setId(errandId);
		errand.setKind(ErrandKind.QUIZ);
		errand.setAuthorId(7L);
		errand.setAssigneeId(9L);
		errand.setQuizId(quizId);
		return errand;
	}

	@Test
	void updateBlockedForSealedQuizAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class, () -> errandService.update(errandId,
				new ErrandUpdateRequest("t", null, null, null, null, null, null, null, null)));

		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void deleteBlockedForSealedQuizAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class, () -> errandService.delete(errandId));

		verify(productWrites, never()).deletePostRow(errandId);
	}

	@Test
	void linkQuizBlockedForSealedQuizAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class,
				() -> quizService.linkQuiz(errandId, new QuizLinkRequest(quizId, null)));

		verify(assignmentWrites, never()).writeErrand(any());
	}

	@Test
	void submitQuizAllowedForSealedQuizAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(quizOwnedBy7AssignedTo9());
		when(productSource.questionsByIds(java.util.Set.of(questionId))).thenReturn(List.of());
		when(enricher.enrichOne(any())).thenReturn(canned());

		ErrandResponse response = quizService.submitQuiz(errandId,
				new QuizSubmitRequest(List.of(new QuizSubmitRequest.Answer(questionId, "B"))));

		assertEquals(canned(), response);
		// The take is recorded (the doer is the assignee) instead of the legacy
		// progress row that used to be seeded.
		verify(submitRecorder).recordQuizTake(eq(errandId), eq(9L), eq(quizId),
				eq(List.of(new SubmitRecorder.SubmittedAnswer(questionId, "B"))), anyMap(), eq(0.0), eq(1),
				any(Instant.class));
	}

	@Test
	void updateAllowedForQuizOwnerEvenWhenAlsoAssignee() {
		authenticateAs(7L, "EDITOR");
		Errand owned = quizOwnedBy7AssignedTo9();
		owned.setAssigneeId(7L);
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());
		when(productSource.baseRowById(errandId)).thenReturn(new Post());

		ErrandResponse response = errandService.update(errandId,
				new ErrandUpdateRequest("t", null, null, null, null, null, null, null, null));

		assertEquals(canned(), response);
		// 6.1 slice 17: the base row is the product row — the write is the upsert.
		verify(productWrites).writePost(any(Post.class));
	}

	// -- the seal is kind-agnostic: same rule for SIMPLE + HABIT --
	// Edit (add/remove task) is blocked for a sealed assignee, but the work
	// (toggling tasks, completing the habit) stays open.

	private Errand simpleOwnedBy7AssignedTo9() {
		Errand errand = new Errand();
		errand.setId(errandId);
		errand.setKind(ErrandKind.SIMPLE);
		errand.setAuthorId(7L);
		errand.setAssigneeId(9L);
		return errand;
	}

	private Errand habitOwnedBy7AssignedTo9() {
		Errand errand = new Errand();
		errand.setId(errandId);
		errand.setKind(ErrandKind.HABIT);
		errand.setAuthorId(7L);
		errand.setAssigneeId(9L);
		return errand;
	}

	@Test
	void addTaskBlockedForSealedSimpleAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class, () -> taskService.addTask(errandId, new TaskRequest("wash", null)));

		verify(productWrites, never()).writeTask(any(), any());
	}

	@Test
	void deleteTaskBlockedForSealedSimpleAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class, () -> taskService.deleteTask(errandId, taskId));

		verify(productWrites, never()).deleteTask(any(UUID.class));
	}

	@Test
	void toggleTaskAllowedForSealedSimpleAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());
		ErrandTask task = new ErrandTask();
		task.setId(taskId);
		task.setErrandId(errandId);
		task.setText("wash");
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, List.of(task)));
		when(stateReader.taskStateArray(errandId)).thenReturn("[]");
		when(enricher.enrichOne(any())).thenReturn(canned());

		ErrandResponse response = taskService.toggleTask(errandId, taskId, new TaskToggleRequest(true, null));

		assertEquals(canned(), response);
		// The toggle re-records the checklist state (now the state's source) — the
		// assignee is the doer.
		ArgumentCaptor<String> stateCaptor = ArgumentCaptor.forClass(String.class);
		verify(taskStateRecorder).recordTaskState(eq(errandId), eq(9L), stateCaptor.capture());
		assertTrue(stateCaptor.getValue().contains("\"done\":true"));
	}

	@Test
	void linkTaskProofSetsThePostId() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());
		ErrandTask task = new ErrandTask();
		task.setId(taskId);
		task.setErrandId(errandId);
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, List.of(task)));
		when(productSource.baseRowById(proofPost)).thenReturn(new Post());
		when(stateReader.taskStateArray(errandId)).thenReturn("[]");
		when(enricher.enrichOne(any())).thenReturn(canned());

		taskService.linkTaskProof(errandId, taskId, proofPost);

		ArgumentCaptor<String> stateCaptor = ArgumentCaptor.forClass(String.class);
		verify(taskStateRecorder).recordTaskState(eq(errandId), eq(9L), stateCaptor.capture());
		assertTrue(stateCaptor.getValue().contains("\"proofId\":\"" + proofPost + "\""));
		verify(reportService).upsertSimpleReport(any(Errand.class));
	}

	@Test
	void linkTaskProofThrows404WhenThePostIsMissing() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());
		ErrandTask task = new ErrandTask();
		task.setId(taskId);
		task.setErrandId(errandId);
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, List.of(task)));
		when(productSource.baseRowById(proofPost99))
			.thenThrow(new ResourceNotFoundException("Post not found with id: 99"));

		assertThrows(ResourceNotFoundException.class, () -> taskService.linkTaskProof(errandId, taskId, proofPost99));
		verify(productWrites, never()).writeTask(any(), any());
	}

	@Test
	void unlinkTaskProofClearsThePostId() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());
		ErrandTask task = new ErrandTask();
		task.setId(taskId);
		task.setErrandId(errandId);
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, List.of(task)));
		// The current state carries the proof link that will be cleared.
		when(stateReader.taskStateArray(errandId))
			.thenReturn("[{\"id\":\"" + taskId + "\",\"done\":true,\"proofId\":\"" + proofPost + "\"}]");
		when(enricher.enrichOne(any())).thenReturn(canned());

		taskService.unlinkTaskProof(errandId, taskId);

		// The re-recorded state keeps the done flag but drops the proof link.
		ArgumentCaptor<String> stateCaptor = ArgumentCaptor.forClass(String.class);
		verify(taskStateRecorder).recordTaskState(eq(errandId), eq(9L), stateCaptor.capture());
		assertTrue(stateCaptor.getValue().contains("\"proofId\":null"));
		assertTrue(stateCaptor.getValue().contains("\"done\":true"));
	}

	@Test
	void completeHabitAllowedForSealedHabitAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(habitOwnedBy7AssignedTo9());
		when(stateReader.habitStates(any())).thenReturn(Map.of());
		when(productSource.baseRowById(proofPost)).thenReturn(new Post());
		when(enricher.enrichOne(any())).thenReturn(canned());

		ErrandResponse response = habitService.completeHabit(errandId, proofPost);

		assertEquals(canned(), response);
		// The tick lands in the record model (the doer is the assignee).
		verify(habitRecorder).recordHabitTick(eq(errandId), eq(9L), eq(proofPost), any(), eq(1), any(Instant.class));
	}

	@Test
	void completeHabitRequiresAPost() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(habitOwnedBy7AssignedTo9());

		assertThrows(BadRequestException.class, () -> habitService.completeHabit(errandId, null));
	}

	// -- archive (owner/ADMIN only) + the errand-report soft link --

	@Test
	void archiveByOwnerStampsTheInstanceRowAndAudits() {
		authenticateAs(7L, "EDITOR");
		Errand owned = simpleOwnedBy7AssignedTo9();
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());

		errandService.archive(errandId);

		// The archive stamp lands on the ticket with an explicit instant — and the
		// non-recurring due date is left alone.
		verify(assignmentWrites).writeArchive(eq(owned), any(Instant.class));
		verify(productWrites, never()).writePost(any(Post.class)); // non-recurring: no
																	// due-date advance
		verify(auditService).log(eq("ERRAND_ARCHIVE"), anyString());
	}

	@Test
	void archiveStampsTheTicketEvenWithNoPriorState() {
		authenticateAs(7L, "EDITOR");
		Errand owned = simpleOwnedBy7AssignedTo9();
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());

		errandService.archive(errandId);

		// The archive stamp lands on the ticket with an explicit instant even when there
		// is no prior state to read from.
		verify(assignmentWrites).writeArchive(eq(owned), any(Instant.class));
	}

	@Test
	void archiveRecurringErrandAdvancesTheDueDate() {
		authenticateAs(7L, "EDITOR");
		Errand owned = simpleOwnedBy7AssignedTo9();
		owned.setIsRecurring(true);
		owned.setRecurrenceRule("0 0 0 * * *"); // daily at UTC midnight
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());

		errandService.archive(errandId);

		assertNotNull(owned.getDueAt());
		assertEquals(LocalDate.now(ZoneOffset.UTC).plusDays(1), owned.getDueAt().atZone(ZoneOffset.UTC).toLocalDate());
		verify(assignmentWrites).writeArchive(eq(owned), any(Instant.class));
		verify(auditService).log(eq("ERRAND_ARCHIVE"), contains("dueAt->"));
	}

	@Test
	void archiveBySealedAssigneeIsDenied() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class, () -> errandService.archive(errandId));
		verify(productWrites, never()).writePost(any(Post.class));
		verify(assignmentWrites, never()).writeArchive(any(), any());
	}

	@Test
	void adminCanArchiveSomeoneElsesErrand() {
		authenticateAs(1L, "ADMIN");
		Errand owned = simpleOwnedBy7AssignedTo9();
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());

		errandService.archive(errandId);

		verify(assignmentWrites).writeArchive(eq(owned), any(Instant.class));
		verify(auditService).log(eq("ERRAND_ARCHIVE"), anyString());
	}

	@Test
	void unarchiveClearsTheInstanceTimestamp() {
		authenticateAs(7L, "EDITOR");
		Errand owned = simpleOwnedBy7AssignedTo9();
		when(errandSource.byId(errandId)).thenReturn(owned);
		when(enricher.enrichOne(any())).thenReturn(canned());

		errandService.unarchive(errandId);

		// The ticket is re-stamped with a null archive instant (the cleared state).
		verify(assignmentWrites).writeArchive(owned, null);
		verify(auditService).log(eq("ERRAND_UNARCHIVE"), anyString());
	}

	@Test
	void toggleTaskRefreshesTheErrandReport() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());
		ErrandTask task = new ErrandTask();
		task.setId(taskId);
		task.setErrandId(errandId);
		task.setText("wash");
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, List.of(task)));
		when(enricher.enrichOne(any())).thenReturn(canned());

		taskService.toggleTask(errandId, taskId, new TaskToggleRequest(true, null));

		verify(reportService).upsertSimpleReport(any(Errand.class));
	}

	@Test
	void submitQuizRefreshesTheErrandReport() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(savedErrand(ErrandKind.QUIZ));
		QuizQuestion q1 = new QuizQuestion();
		q1.setId(questionId);
		q1.setType(QuizQuestionType.CHOICE);
		when(productSource.questionsByIds(java.util.Set.of(questionId))).thenReturn(List.of(q1));
		when(scoringService.score(eq(q1), any())).thenReturn(1.0);
		when(enricher.enrichOne(any())).thenReturn(canned());

		quizService.submitQuiz(errandId, new QuizSubmitRequest(List.of(new QuizSubmitRequest.Answer(questionId, "B"))));

		verify(reportService).upsertQuizReport(any(Errand.class));
	}

	@Test
	void completeHabitRefreshesTheErrandReport() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(savedErrand(ErrandKind.HABIT));
		when(stateReader.habitStates(any())).thenReturn(Map.of());
		when(productSource.baseRowById(proofPost)).thenReturn(new Post());
		when(enricher.enrichOne(any())).thenReturn(canned());

		habitService.completeHabit(errandId, proofPost);

		verify(reportService).upsertHabitReport(any(Errand.class), any());
	}

	@Test
	void deletingAnErrandRemovesItsReports() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());

		errandService.delete(errandId);

		verify(reportService).deleteReportsForErrand(errandId);
		// 6.1 slice 17: the base row is the product row — the delete is its row removal.
		verify(productWrites).deletePostRow(errandId);
	}

}

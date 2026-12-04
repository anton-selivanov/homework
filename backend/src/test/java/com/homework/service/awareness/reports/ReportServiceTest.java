package com.homework.service.awareness.reports;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.Post;
import com.homework.carrier.User;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.HabitStateRecorder;
import com.homework.service.record.RecordStateReader;
import com.homework.service.record.TaskStateRecorder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Mock-based tests for the {@link ReportService} report-post lifecycle: creating vs
 * updating the single report per errand, resolving the newest report, scoping reports to
 * the current viewer, and reverting a habit when its proof post is deleted. The errand→
 * report association is delegated to the {@link ReferenceIndex} (mocked here); the pure
 * content builders are covered separately in {@link ReportGrammarTest}; the quiz-detail
 * rendering in {@link QuizReportAssemblerTest}.
 */
class ReportServiceTest {

	private final UUID errand5 = UUID.randomUUID();

	private final UUID errand7 = UUID.randomUUID();

	private final UUID errand10 = UUID.randomUUID();

	private final UUID post1 = UUID.randomUUID();

	private final UUID post2 = UUID.randomUUID();

	private final UUID post99 = UUID.randomUUID();

	private final UUID task1 = UUID.randomUUID();

	private final UUID task5 = UUID.randomUUID();

	private final UUID task6 = UUID.randomUUID();

	private final UUID proof42 = UUID.randomUUID();

	private final UUID proof7 = UUID.randomUUID();

	private ErrandSource errandSource;

	private ProductSource productSource;

	private ProductWrites productWrites;

	private RecordStateReader stateReader;

	private AuditService auditService;

	private QuizReportAssembler assembler;

	private ReportIndex reportIndex;

	private ContentModel contentIndex;

	private TaskStateRecorder taskStateRecorder;

	private HabitStateRecorder habitStateRecorder;

	private ReportService service;

	@BeforeEach
	void setUp() {
		errandSource = mock(ErrandSource.class);
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		stateReader = mock(RecordStateReader.class);
		auditService = mock(AuditService.class);
		assembler = mock(QuizReportAssembler.class);
		reportIndex = mock(ReportIndex.class);
		contentIndex = mock(ContentModel.class);
		taskStateRecorder = mock(TaskStateRecorder.class);
		habitStateRecorder = mock(HabitStateRecorder.class);
		service = new ReportService(errandSource, productSource, productWrites, stateReader, auditService, assembler,
				reportIndex, contentIndex, new ObjectMapper(), taskStateRecorder, habitStateRecorder);
	}

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	private void authenticateAs(Long userId) {
		User user = new User();
		user.setId(userId);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private Post post(UUID id) {
		Post p = new Post();
		p.setId(id);
		return p;
	}

	private Errand errand(UUID id, String title) {
		Errand e = new Errand();
		e.setId(id);
		e.setTitle(title);
		return e;
	}

	@Test
	void upsertSimpleReportCreatesAReportWhenNoneExists() {
		ErrandTask wash = new ErrandTask();
		wash.setId(task1);
		wash.setText("wash");
		when(productSource.tasksForErrands(List.of(errand5))).thenReturn(Map.of(errand5, List.of(wash)));
		when(stateReader.taskStateArray(errand5))
			.thenReturn("[{\"id\":\"" + task1 + "\",\"done\":true,\"proofId\":null}]");
		when(reportIndex.latestReportPostId(errand5)).thenReturn(null);
		// Product-primary (6.1 slice 17): the report post is written through the shared
		// write path (the id from the post_id_seq sequence).

		Post result = service.upsertSimpleReport(errand(errand5, "Chores"));

		assertTrue(result.getContent().startsWith(ReportGrammar.markerFor(errand5)));
		assertTrue(result.getContent().contains("1 of 1 done (100%)"));
		verify(auditService).log(eq(AuditAction.ERRAND_REPORT_UPDATE), contains("created"));
		verify(productWrites).writePost(any(Post.class));
	}

	@Test
	void upsertSimpleReportUpdatesTheNewestExistingReport() {
		when(productSource.tasksForErrands(List.of(errand5))).thenReturn(Map.of());
		Post existing = post(post99);
		when(reportIndex.latestReportPostId(errand5)).thenReturn(post99);
		// Product-primary (6.1 slice 17): the existing report is read through the shared
		// base-row read.
		when(productSource.baseRowById(post99)).thenReturn(existing);

		Post result = service.upsertSimpleReport(errand(errand5, "Chores"));

		assertSame(existing, result);
		verify(auditService).log(eq(AuditAction.ERRAND_REPORT_UPDATE), contains("updated"));
		verify(productWrites).writePost(existing);
	}

	@Test
	void latestReportPostIdDelegatesToTheCrossLinkIndex() {
		when(reportIndex.latestReportPostId(errand5)).thenReturn(post2);

		assertEquals(post2, service.latestReportPostId(errand5));
	}

	@Test
	void resetHabitOnProofDeletedRevertsTheReferencingHabit() {
		UUID errandId = errand7;
		when(reportIndex.errandWithProofPost(proof42)).thenReturn(errandId);
		Errand habit = errand(errandId, "Drink water");
		habit.setAssigneeId(9L);
		when(errandSource.byId(errandId)).thenReturn(habit);
		// The record model's habit state (current/longest streak + last day).
		when(stateReader.habitStates(Set.of(errandId)))
			.thenReturn(Map.of(errandId, new RecordStateReader.HabitState(2, 3, LocalDate.of(2024, 1, 1), true)));

		service.resetHabitOnProofDeleted(proof42);

		// The reset is an append-only `reset` record (not a `state` one — the tick-day
		// derivation counts those), in the caller's transaction. The doer is the
		// assignee.
		verify(habitStateRecorder).recordHabitState(errandId, 9L, 2.0, 3, "reset", true, null);
	}

	@Test
	void resetHabitOnProofDeletedIsANoOpWhenNoErrandReferencesTheProof() {
		when(reportIndex.errandWithProofPost(proof42)).thenReturn(null);

		service.resetHabitOnProofDeleted(proof42);

		verify(habitStateRecorder, never()).recordHabitState(any(UUID.class), any(), any(), any(), any(), anyBoolean(),
				any());
	}

	@Test
	void clearTaskProofForPostRewritesTheStateArrayAndRecordsIt() {
		UUID errandId = errand5;
		Errand ticket = errand(errandId, "Chores");
		ticket.setAssigneeId(9L);
		when(errandSource.byId(errandId)).thenReturn(ticket);
		when(stateReader.errandsReferencingProof(proof42)).thenReturn(List.of(errandId));
		when(stateReader.taskStateArray(errandId)).thenReturn("[{\"id\":\"" + task5 + "\",\"done\":true,\"proofId\":\""
				+ proof42 + "\"},{\"id\":\"" + task6 + "\",\"done\":false,\"proofId\":\"" + proof7 + "\"}]");

		service.clearTaskProofForPost(proof42);

		// The offending entry's proofId is nulled, the other entry's is preserved, and
		// the rewritten array is re-recorded as one append-only state record (the doer is
		// the assignee).
		ArgumentCaptor<String> stateCaptor = ArgumentCaptor.forClass(String.class);
		verify(taskStateRecorder).recordTaskState(eq(errandId), eq(9L), stateCaptor.capture());
		assertTrue(stateCaptor.getValue().contains("\"id\":\"" + task5 + "\",\"done\":true,\"proofId\":null"));
		assertTrue(stateCaptor.getValue()
			.contains("\"id\":\"" + task6 + "\",\"done\":false,\"proofId\":\"" + proof7 + "\""));
	}

	@Test
	void clearTaskProofForPostIsANoOpWhenNoStateReferencesTheProof() {
		when(stateReader.errandsReferencingProof(proof42)).thenReturn(List.of());

		service.clearTaskProofForPost(proof42);

		verify(taskStateRecorder, never()).recordTaskState(any(UUID.class), any(), any());
	}

	@Test
	void reportPostIdsForViewerReturnsOnlyTheViewersErrandReports() {
		authenticateAs(3L);
		Errand mine = errand(errand10, "Mine");
		mine.setAuthorId(3L);
		when(errandSource.all()).thenReturn(List.of(mine));
		when(reportIndex.reportPostIdsForErrands(Set.of(errand10))).thenReturn(Set.of(post1, post2));

		Set<UUID> visible = service.reportPostIdsForViewer();

		assertEquals(Set.of(post1, post2), visible);
	}

}

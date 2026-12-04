package com.homework.service.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.errand.TaskRequest;
import com.homework.dto.errand.TaskToggleRequest;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.Post;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.service.assignment.ErrandSource;
import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.RecordStateReader;
import com.homework.service.record.TaskStateRecorder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the SIMPLE errand task operations: the checklist is editable only by a
 * non-sealed user, a task must belong to its errand (404 otherwise), toggling requires a
 * field, and proof posts are validated before being linked.
 */
class ErrandTaskServiceTest {

	private final UUID errandId = UUID.randomUUID();

	private final UUID taskId = UUID.randomUUID();

	private final UUID proofPost = UUID.randomUUID();

	private ErrandSource errandSource;

	private ProductSource productSource;

	private RecordStateReader stateReader;

	private TaskStateRecorder recorder;

	private ProductWrites productWrites;

	private ErrandTaskService taskService;

	@BeforeEach
	void setUp() {
		errandSource = mock(ErrandSource.class);
		productSource = mock(ProductSource.class);
		stateReader = mock(RecordStateReader.class);
		ErrandLookup lookup = new ErrandLookup(errandSource, mock(SubjectAccess.class));
		recorder = mock(TaskStateRecorder.class);
		productWrites = mock(ProductWrites.class);
		taskService = new ErrandTaskService(lookup, mock(ErrandEnricher.class), productSource, stateReader,
				mock(AuditService.class), mock(ReportService.class), recorder, productWrites, new ObjectMapper());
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

	private Errand simpleOwnedBy7AssignedTo9() {
		Errand e = new Errand();
		e.setId(errandId);
		e.setKind(ErrandKind.SIMPLE);
		e.setAuthorId(7L);
		e.setAssigneeId(9L);
		return e;
	}

	private Errand simpleOwnedBy7() {
		Errand e = new Errand();
		e.setId(errandId);
		e.setKind(ErrandKind.SIMPLE);
		e.setAuthorId(7L);
		return e;
	}

	/**
	 * Stubs errand 11's checklist (the product read) as carrying one task with the given
	 * id.
	 */
	private void withTask(UUID taskId) {
		ErrandTask task = new ErrandTask();
		task.setId(taskId);
		task.setErrandId(errandId);
		task.setText("wash");
		task.setOrderNumber(1);
		task.setWeight(1);
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, List.of(task)));
	}

	/** Stubs errand 11's checklist (the product read) as carrying {@code n} tasks. */
	private void withChecklistOfSize(int n) {
		List<ErrandTask> tasks = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			ErrandTask t = new ErrandTask();
			t.setId(UUID.randomUUID());
			t.setErrandId(errandId);
			t.setText("task " + i);
			t.setOrderNumber(i);
			t.setWeight(1);
			tasks.add(t);
		}
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, tasks));
	}

	@Test
	void addTaskAppendsToTheChecklistWithDefaultWeight() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7());
		withChecklistOfSize(1);
		when(productWrites.nextTaskId()).thenReturn(taskId);
		when(stateReader.taskStateArray(errandId)).thenReturn("[]");

		taskService.addTask(errandId, new TaskRequest("do it", null));

		ArgumentCaptor<ErrandTask> captor = ArgumentCaptor.forClass(ErrandTask.class);
		verify(productWrites).writeTask(captor.capture(), any(Errand.class));
		assertEquals(taskId, captor.getValue().getId());
		assertEquals(1, captor.getValue().getOrderNumber());
		assertEquals("do it", captor.getValue().getText());
		assertEquals(1, captor.getValue().getWeight());

		// The new task is re-recorded in the checklist state (one append-only `state`
		// record — now the state's source, the legacy instance row is gone).
		ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
		verify(recorder).recordTaskState(eq(errandId), isNull(), jsonCaptor.capture());
		assertTrue(jsonCaptor.getValue().contains("\"id\":\"" + taskId + "\""));
		assertTrue(jsonCaptor.getValue().contains("\"done\":false"));
	}

	@Test
	void addTaskPersistsTheProductRowAtWriteTime() {
		authenticateAs(7L, "EDITOR");
		Errand errand = simpleOwnedBy7();
		when(errandSource.byId(errandId)).thenReturn(errand);
		withChecklistOfSize(0);
		when(productWrites.nextTaskId()).thenReturn(taskId);
		when(stateReader.taskStateArray(errandId)).thenReturn("[]");

		taskService.addTask(errandId, new TaskRequest("do it", 2));

		// The write path persists the task's product row in the same transaction (the
		// errand-decommission write slice — not only the read-time self-heal).
		ArgumentCaptor<ErrandTask> taskCaptor = ArgumentCaptor.forClass(ErrandTask.class);
		ArgumentCaptor<Errand> errandCaptor = ArgumentCaptor.forClass(Errand.class);
		verify(productWrites).writeTask(taskCaptor.capture(), errandCaptor.capture());
		assertEquals(taskId, taskCaptor.getValue().getId());
		assertEquals("do it", taskCaptor.getValue().getText());
		assertEquals(errand.getId(), errandCaptor.getValue().getId());
	}

	@Test
	void deleteTaskRemovesTheProductRowAtWriteTime() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7());
		withTask(taskId);
		when(stateReader.taskStateArray(errandId)).thenReturn("[]");

		taskService.deleteTask(errandId, taskId);

		verify(productWrites).deleteTask(taskId);
	}

	@Test
	void addTaskRejectsANonSimpleErrand() {
		authenticateAs(7L, "EDITOR");
		Errand quiz = new Errand();
		quiz.setId(errandId);
		quiz.setKind(ErrandKind.QUIZ);
		quiz.setAuthorId(7L);
		when(errandSource.byId(errandId)).thenReturn(quiz);

		assertThrows(BadRequestException.class, () -> taskService.addTask(errandId, new TaskRequest("x", null)));
		verify(productWrites, never()).writeTask(any(), any());
	}

	@Test
	void addTaskDeniedForSealedAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class, () -> taskService.addTask(errandId, new TaskRequest("x", null)));
		verify(productWrites, never()).writeTask(any(), any());
	}

	@Test
	void toggleTaskRequiresAtLeastOneField() {
		authenticateAs(7L, "EDITOR");
		assertThrows(BadRequestException.class,
				() -> taskService.toggleTask(errandId, taskId, new TaskToggleRequest(null, null)));
	}

	@Test
	void toggleTaskUpdatesWeightAndSeedsDoneState() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7());
		withTask(taskId);
		when(stateReader.taskStateArray(errandId)).thenReturn("[]");

		taskService.toggleTask(errandId, taskId, new TaskToggleRequest(true, 3));

		// The weight change re-syncs the product row (the specs field) with the new
		// weight.
		ArgumentCaptor<ErrandTask> taskCaptor = ArgumentCaptor.forClass(ErrandTask.class);
		verify(productWrites).writeTask(taskCaptor.capture(), any(Errand.class));
		assertEquals(3, taskCaptor.getValue().getWeight());
		// The toggle re-records the checklist state as one append-only `state` record
		// (the record is the checklist state's source now the legacy instance row is
		// gone).
		ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
		verify(recorder).recordTaskState(eq(errandId), isNull(), jsonCaptor.capture());
		assertTrue(jsonCaptor.getValue().contains("\"id\":\"" + taskId + "\""));
		assertTrue(jsonCaptor.getValue().contains("\"done\":true"));
	}

	@Test
	void toggleTaskRejectsAForeignTask() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7());
		// task 5 belongs to errand 99, so errand 11's checklist read does not include it
		when(productSource.tasksForErrands(List.of(errandId))).thenReturn(Map.of(errandId, List.of()));

		assertThrows(ResourceNotFoundException.class,
				() -> taskService.toggleTask(errandId, taskId, new TaskToggleRequest(true, null)));
	}

	@Test
	void linkTaskProofRejectsAMissingPost() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7());
		withTask(taskId);
		// 6.1 slice 17: the proof post is resolved through the shared base-row read.
		when(productSource.baseRowById(proofPost))
			.thenThrow(new ResourceNotFoundException("Post not found with id: 42"));

		assertThrows(ResourceNotFoundException.class, () -> taskService.linkTaskProof(errandId, taskId, proofPost));
	}

	@Test
	void linkTaskProofSeedsTheLinkedPost() {
		authenticateAs(7L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7());
		withTask(taskId);
		// 6.1 slice 17: the proof post is resolved through the shared base-row read.
		when(productSource.baseRowById(proofPost)).thenReturn(new Post());
		when(stateReader.taskStateArray(errandId)).thenReturn("[]");

		taskService.linkTaskProof(errandId, taskId, proofPost);

		// The proof link re-records the checklist state (the newest `state` record is
		// the checklist state's source now the legacy instance row is gone).
		ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
		verify(recorder).recordTaskState(eq(errandId), isNull(), jsonCaptor.capture());
		assertTrue(jsonCaptor.getValue().contains("\"id\":\"" + taskId + "\""));
		assertTrue(jsonCaptor.getValue().contains("\"proofId\":\"" + proofPost + "\""));
	}

	@Test
	void deleteTaskDeniedForSealedAssignee() {
		authenticateAs(9L, "EDITOR");
		when(errandSource.byId(errandId)).thenReturn(simpleOwnedBy7AssignedTo9());

		assertThrows(AccessDeniedException.class, () -> taskService.deleteTask(errandId, taskId));
		verify(productWrites, never()).deleteTask(any(UUID.class));
	}

}

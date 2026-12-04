package com.homework.service.assignment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.assignment.AssignmentResponse;
import com.homework.dto.paging.PagedResponse;
import com.homework.entity.Assignment;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.AssignmentRepository;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The assignment read service (refactor plan step 5.3, slice 5): the {@code legacyId}
 * bridge is resolved from the ticket's {@code references.base} via {@code product_id_map}
 * (batched for the list, single for the get; unmapped rows degrade to a null bridge id),
 * the kind filter narrows before the bridge lookup, and the assignee filter scopes to the
 * typed edge.
 */
class AssignmentServiceTest {

	private final AssignmentRepository repository = mock(AssignmentRepository.class);

	private final ObjectMapper mapper = new ObjectMapper();

	private final AssignmentIds ids = mock(AssignmentIds.class);

	private final AssignmentService service = new AssignmentService(repository, mapper, ids);

	private final UUID legacyId = UUID.randomUUID();

	private Assignment row(UUID id, String kinds) {
		Assignment a = new Assignment();
		a.setId(id);
		a.setKinds(kinds);
		a.setName("n");
		a.setAssignee(7L);
		return a;
	}

	@Test
	void listBridgesTheLegacyIds() {
		UUID habit = UUID.randomUUID();
		UUID task = UUID.randomUUID();
		when(repository.findAllByOrderByCreatedDesc())
			.thenReturn(List.of(row(habit, "[\"habit\"]"), row(task, "[\"task-do\"]")));
		when(ids.baseProductIds(List.of(habit, task))).thenReturn(Map.of(habit, legacyId));

		PagedResponse<AssignmentResponse> page = service.list(null, null, 0, 10);

		InOrder order = inOrder(repository, ids);
		order.verify(repository).findAllByOrderByCreatedDesc();
		order.verify(ids).baseProductIds(List.of(habit, task));

		assertEquals(2, page.items().size());
		assertEquals(legacyId, page.items().get(0).legacyId());
		// The unmapped row degrades to a null bridge id (it cannot be navigated by a
		// legacy id while writes travel the legacy endpoints).
		assertNull(page.items().get(1).legacyId());
	}

	@Test
	void listFiltersByKindBeforeBridging() {
		UUID habit = UUID.randomUUID();
		UUID task = UUID.randomUUID();
		when(repository.findAllByOrderByCreatedDesc())
			.thenReturn(List.of(row(habit, "[\"habit\"]"), row(task, "[\"task-do\"]")));
		when(ids.baseProductIds(List.of(habit))).thenReturn(Map.of(habit, legacyId));

		PagedResponse<AssignmentResponse> page = service.list("habit", null, 0, 10);

		assertEquals(1, page.items().size());
		assertEquals("habit", page.items().get(0).kinds().get(0));
		// The bridge lookup only covers the rows that survive the filter.
		verify(ids).baseProductIds(List.of(habit));
	}

	@Test
	void listScopesByTheTypedAssigneeEdge() {
		UUID habit = UUID.randomUUID();
		when(repository.findByAssigneeOrderByCreatedDesc(9L)).thenReturn(List.of(row(habit, "[\"habit\"]")));
		when(ids.baseProductIds(List.of(habit))).thenReturn(Map.of(habit, legacyId));

		PagedResponse<AssignmentResponse> page = service.list(null, 9L, 0, 10);

		verify(repository).findByAssigneeOrderByCreatedDesc(9L);
		assertEquals(1, page.items().size());
		// The row comes back untouched (its own assignee), the scoping was the
		// repository query's job.
		assertEquals(7L, page.items().get(0).assignee().longValue());
	}

	@Test
	void getBridgesTheLegacyId() {
		UUID id = UUID.randomUUID();
		when(repository.findById(id)).thenReturn(Optional.of(row(id, "[\"quiz-take\"]")));
		when(ids.baseProductId(id)).thenReturn(legacyId);

		AssignmentResponse response = service.get(id);

		InOrder order = inOrder(repository, ids);
		order.verify(repository).findById(id);
		order.verify(ids).baseProductId(id);
		assertEquals(legacyId, response.legacyId());
	}

	@Test
	void getThrowsWhenTheAssignmentIsMissing() {
		when(repository.findById(any(UUID.class))).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> service.get(UUID.randomUUID()));
	}

	@Test
	void getByBaseProductIdResolvesTheTicketThenReturnsTheRow() {
		UUID id = UUID.randomUUID();
		when(ids.assignmentIdFor(legacyId)).thenReturn(id);
		when(repository.findById(id)).thenReturn(Optional.of(row(id, "[\"quiz-take\"]")));

		AssignmentResponse response = service.getByBaseProductId(legacyId);

		InOrder order = inOrder(ids, repository);
		order.verify(ids).assignmentIdFor(legacyId);
		order.verify(repository).findById(id);
		// The bridge is the legacy id the request named — no second lookup needed.
		assertEquals(legacyId, response.legacyId());
	}

	@Test
	void getByBaseProductIdThrowsWhenNothingIsMapped() {
		when(ids.assignmentIdFor(legacyId)).thenReturn(null);

		assertThrows(ResourceNotFoundException.class, () -> service.getByBaseProductId(legacyId));
	}

}

package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.paging.PagedResponse;
import com.homework.dto.record.RecordResponse;
import com.homework.entity.Record;
import com.homework.repository.RecordRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The record read service (refactor plan step 5.3, slice 6): the event filter is a
 * permissive exact match on the fact name, the actor filter scopes to the typed edge, and
 * the assignment filter (the detail read) matches the {@code details.assignmentId} fact —
 * thing-edges are data (D9/P6). A missing or malformed {@code details} never fails the
 * list; it simply does not match.
 */
class RecordServiceTest {

	private static final Instant TS = Instant.parse("2026-01-01T00:00:00Z");

	private final RecordRepository repository = mock(RecordRepository.class);

	private final ObjectMapper mapper = new ObjectMapper();

	private final RecordService service = new RecordService(repository, mapper);

	private Record row(UUID id, String event, Long actor, String details) {
		Record r = new Record();
		r.setId(id);
		r.setEvent(event);
		r.setActor(actor);
		r.setDetails(details);
		r.setOccurred(TS);
		return r;
	}

	@Test
	void listReturnsEveryRowUnfiltered() {
		Record a = row(UUID.randomUUID(), "submission", 7L, null);
		Record b = row(UUID.randomUUID(), "state", null, "{\"note\":\"x\"}");
		when(repository.findAllByOrderByOccurredDesc()).thenReturn(List.of(a, b));

		PagedResponse<RecordResponse> page = service.list(null, null, null, 0, 10);

		assertEquals(2, page.items().size());
		assertNull(page.items().get(0).details(), "an absent details maps to null");
		assertEquals("x", page.items().get(1).details().get("note").asText());
	}

	@Test
	void listFiltersByEventName() {
		Record submission = row(UUID.randomUUID(), "submission", 7L, null);
		Record state = row(UUID.randomUUID(), "state", 7L, null);
		when(repository.findAllByOrderByOccurredDesc()).thenReturn(List.of(submission, state));

		PagedResponse<RecordResponse> page = service.list("submission", null, null, 0, 10);

		assertEquals(1, page.items().size());
		assertEquals("submission", page.items().get(0).event());
	}

	@Test
	void listScopesByTheTypedActorEdge() {
		Record mine = row(UUID.randomUUID(), "submission", 7L, null);
		when(repository.findByActorOrderByOccurredDesc(7L)).thenReturn(List.of(mine));

		PagedResponse<RecordResponse> page = service.list(null, 7L, null, 0, 10);

		assertEquals(1, page.items().size());
		assertEquals(7L, page.items().get(0).actor().longValue());
	}

	@Test
	void listFiltersByTheAssignmentNamedInDetails() {
		UUID assignment = UUID.randomUUID();
		Record mine = row(UUID.randomUUID(), "state", 7L,
				"{\"score\":3,\"total\":7,\"assignmentId\":\"" + assignment + "\"}");
		Record other = row(UUID.randomUUID(), "state", 7L,
				"{\"score\":1,\"total\":2,\"assignmentId\":\"" + UUID.randomUUID() + "\"}");
		Record unattached = row(UUID.randomUUID(), "action", null, "{\"note\":\"audit\"}");
		when(repository.findAllByOrderByOccurredDesc()).thenReturn(List.of(mine, other, unattached));

		PagedResponse<RecordResponse> page = service.list(null, null, assignment, 0, 10);

		assertEquals(1, page.items().size());
		assertEquals(mine.getId(), page.items().get(0).id());
	}

	@Test
	void aMalformedDetailsNeverFailsTheAssignmentFilter() {
		Record broken = row(UUID.randomUUID(), "state", 7L, "not-json-at-all");
		Record fine = row(UUID.randomUUID(), "state", 7L, null);
		when(repository.findAllByOrderByOccurredDesc()).thenReturn(List.of(broken, fine));

		PagedResponse<RecordResponse> page = service.list(null, null, UUID.randomUUID(), 0, 10);

		assertEquals(0, page.items().size(), "neither a malformed nor an unattached details names the assignment");
	}

}

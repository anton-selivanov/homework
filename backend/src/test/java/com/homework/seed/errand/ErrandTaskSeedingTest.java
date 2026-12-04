package com.homework.seed.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandTask;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.seed.SeedData.TaskSeed;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.TaskStateRecorder;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the SIMPLE errand checklist seeding: task ordering + default weight, and
 * the seeded initial done flags recorded as one append-only {@code state} record (the
 * task rows no longer carry the done state — it lives in the record). The seed now
 * persists the {@code ["task"]} product rows at write time (the legacy {@code task} table
 * is gone, refactor plan 6.1, slice 13).
 */
class ErrandTaskSeedingTest {

	private final ProductWrites productWrites = mock(ProductWrites.class);

	private final TaskStateRecorder taskStateRecorder = mock(TaskStateRecorder.class);

	private final ErrandTaskSeeding seeding = new ErrandTaskSeeding(productWrites, new ObjectMapper(),
			taskStateRecorder, mock(PersonRepository.class), mock(PersonUserMapper.class));

	private static final UUID ERRAND_ID = UUID.randomUUID();

	private static final UUID SUBJECT = UUID.randomUUID();

	private static final UUID TASK_ID_1 = UUID.randomUUID();

	private static final UUID TASK_ID_2 = UUID.randomUUID();

	private static Errand errand(UUID id) {
		Errand e = new Errand();
		e.setId(id);
		e.setAuthorId(1L);
		e.setSubjectId(SUBJECT);
		return e;
	}

	@Test
	void ordersTasksFromOneWithDefaultWeightAndSeedsInstanceState() {
		when(productWrites.nextTaskId()).thenReturn(TASK_ID_1, TASK_ID_2);
		Errand errand = errand(ERRAND_ID);

		seeding.seed(errand, List.of(new TaskSeed("a", true), new TaskSeed("b", false)));

		ArgumentCaptor<ErrandTask> captor = ArgumentCaptor.forClass(ErrandTask.class);
		verify(productWrites, times(2)).writeTask(captor.capture(), any(Errand.class));
		ErrandTask first = captor.getAllValues().get(0);
		ErrandTask second = captor.getAllValues().get(1);

		assertEquals(TASK_ID_1, first.getId());
		assertEquals(ERRAND_ID, first.getErrandId());
		assertEquals(1, first.getOrderNumber());
		assertEquals("a", first.getText());
		assertEquals(1, first.getWeight());
		assertEquals(TASK_ID_2, second.getId());
		assertEquals(2, second.getOrderNumber());
		assertEquals("b", second.getText());
		assertEquals(1, second.getWeight());

		// The seeded initial done flags are recorded as one append-only state record (a
		// system fact, the TaskStateRecorder shape).
		ArgumentCaptor<String> stateCaptor = ArgumentCaptor.forClass(String.class);
		verify(taskStateRecorder).recordTaskState(eq(ERRAND_ID), isNull(), stateCaptor.capture());
		String state = stateCaptor.getValue();
		assertTrue(state.contains("\"id\":\"" + TASK_ID_1 + "\""));
		assertTrue(state.contains("\"done\":true"));
		assertTrue(state.contains("\"id\":\"" + TASK_ID_2 + "\""));
		assertTrue(state.contains("\"done\":false"));
	}

	@Test
	void doesNothingWhenTasksAreAbsent() {
		seeding.seed(errand(ERRAND_ID), null);
		verify(productWrites, never()).writeTask(any(ErrandTask.class), any(Errand.class));
		verify(taskStateRecorder, never()).recordTaskState(any(UUID.class), any(), any());
	}

}

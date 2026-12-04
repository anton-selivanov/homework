package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.service.assignment.AssignmentIds;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The SIMPLE checklist's state recorder (refactor plan step 5.3, slice 6): a state
 * mutation re-records the checklist's current TaskState array as one append-only
 * {@code state} record (the newest record is the current state for the re-pointed detail
 * read) with the doer on the typed {@code actor} edge and the assignment bridge in
 * {@code details} — silently skipped when the 5-table targets are missing (the legacy
 * progress shadow went with its table's drop, slice 9).
 */
class TaskStateRecorderTest {

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final ObjectMapper mapper = new ObjectMapper();

	private final TaskStateRecorder recorder = new TaskStateRecorder(mapper, new AssignmentIds(jdbcTemplate),
			new RecordStore(jdbcTemplate));

	private static final UUID errandId = UUID.randomUUID();

	@Test
	void recordsTheStateArrayWithTheAssignmentBridge() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of(assignment));

		recorder.recordTaskState(errandId, 9L, "[{\"id\":5,\"done\":true,\"proofId\":7}]");

		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("state"), eq(9L),
				argThat((String s) -> s.contains("\"answers\"") && s.contains("\"id\":5") && s.contains("\"done\":true")
						&& s.contains("\"proofId\":7") && s.contains("\"assignmentId\":\"" + assignment + "\"")),
				any(java.sql.Timestamp.class));
	}

	@Test
	void aNullDoerYieldsASystemRecord() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of());

		recorder.recordTaskState(errandId, null, null);

		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("state"), isNull(), any(),
				any(java.sql.Timestamp.class));
	}

}

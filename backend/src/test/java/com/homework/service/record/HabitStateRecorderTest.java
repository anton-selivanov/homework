package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.service.assignment.AssignmentIds;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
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
 * The HABIT state's write-time recorder (refactor plan step 6.1, slice 7): the seeded
 * initial streak is a {@code state} record in the legacy-copy shape (occurred on the
 * seeded last-completion day), the "done today" reset is a distinct {@code reset} record
 * (never a {@code state} one — the tick-day derivation counts those as ticks) — both
 * carry the doer on the typed {@code actor} edge and the assignment bridge in
 * {@code details}; silently skipped when the 5-table targets are missing (the legacy
 * progress shadow went with its table's drop, slice 9).
 */
class HabitStateRecorderTest {

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final ObjectMapper mapper = new ObjectMapper();

	private final HabitStateRecorder recorder = new HabitStateRecorder(mapper, new AssignmentIds(jdbcTemplate),
			new RecordStore(jdbcTemplate));

	private static final UUID errandId = UUID.randomUUID();

	@Test
	void theSeededStreakIsAStateRecordInTheMirrorShape() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of(assignment));
		Instant lastCompleted = Instant.parse("2026-01-13T00:00:00Z");

		recorder.recordHabitState(errandId, 9L, 3.0, 5, "state", false, lastCompleted);

		// The legacy-copy shape: score / total / assignmentId — the doer on the actor
		// edge, occurred on the seeded last-completion day (not "now").
		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("state"), eq(9L),
				argThat((String s) -> s.contains("\"score\":3.0") && s.contains("\"total\":5")
						&& s.contains("\"assignmentId\":\"" + assignment + "\"") && !s.contains("updatedAt")),
				any(java.sql.Timestamp.class));
	}

	@Test
	void theResetIsItsOwnEventWithTheClearedFlag() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of());

		recorder.recordHabitState(errandId, 9L, 2.0, 3, "reset", true, null);

		// A `reset` event (NOT `state` — the tick-day derivation counts state days),
		// the cleared flag in details, the doer on the typed actor edge.
		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("reset"), eq(9L),
				argThat((String s) -> s.contains("\"score\":2.0") && s.contains("\"total\":3")
						&& s.contains("\"updatedAt\":null") && !s.contains("assignmentId")),
				any(java.sql.Timestamp.class));
	}

	@Test
	void aNullDoerYieldsASystemRecord() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of());

		recorder.recordHabitState(errandId, null, null, null, "state", false, null);

		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("state"), isNull(), isNull(),
				any(java.sql.Timestamp.class));
	}

}

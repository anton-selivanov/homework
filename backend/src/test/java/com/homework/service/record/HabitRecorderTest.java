package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.service.assignment.AssignmentIds;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The recurring (habit) ball lifecycle (refactor plan step 3.5): a no-op when the 5-table
 * targets are absent; otherwise one {@code proof} product (the habit's title as name, the
 * doer in authors, the evidence post's product as a references link) plus one append-only
 * {@code completion} record (the <b>streak derived from records</b> — the consecutive-day
 * run of the assignment's tick days — plus the proof references + assignmentId when the
 * maps resolve them) — the doer on the typed {@code actor} edge. A second tick appends
 * new rows; nothing is ever updated.
 */
class HabitRecorderTest {

	private static final Instant TICK_ONE = Instant.parse("2026-11-16T10:00:00Z");

	private static final LocalDate DAY_ONE = LocalDate.parse("2026-11-16");

	private static final UUID PROOF_POST_PRODUCT = UUID.fromString("11111111-1111-1111-1111-111111111111");

	private static final UUID ASSIGNMENT = UUID.fromString("33333333-3333-3333-3333-333333333333");

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final ObjectMapper mapper = new ObjectMapper();

	private final HabitRecorder recorder = new HabitRecorder(jdbcTemplate, mapper, new AssignmentIds(jdbcTemplate),
			new RecordStore(jdbcTemplate));

	private static final UUID errandId = UUID.randomUUID();

	private static final UUID proofPost = UUID.randomUUID();

	private void mapsResolve() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of(ASSIGNMENT));
	}

	@Test
	void unresolvedAssignmentFallsBackToTheLegacyStreak() {
		when(jdbcTemplate.query(contains("FROM assignment a"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of());

		recorder.recordHabitTick(errandId, 9L, proofPost, "Daily reading", 3, TICK_ONE);

		// Unresolved assignment: the caller's legacy counter is the recorded streak (no
		// assignmentId in the record); the evidence post is its own product (identity) so
		// the tick still lands with the proof reference (product + record).
		verify(jdbcTemplate).update(contains("INSERT INTO product"), any(UUID.class), eq("[\"proof\"]"),
				eq("Daily reading"), isNull(), eq("[9]"),
				argThat((String r) -> r != null && r.contains(proofPost.toString())), eq("{}"),
				eq(java.sql.Timestamp.from(TICK_ONE)), eq(java.sql.Timestamp.from(TICK_ONE)));
		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("completion"), eq(9L),
				argThat((String s) -> s.contains("\"streak\":3") && s.contains("\"proofPostId\":\"" + proofPost + "\"")
						&& s.contains("\"proofProductId\":\"") && !s.contains("assignmentId")),
				eq(java.sql.Timestamp.from(TICK_ONE)));
	}

	@Test
	void theStreakIsDerivedFromConsecutiveRecordDays() {
		mapsResolve();
		// Prior ticks on 2026-11-15 and 2026-11-14 (one live completion + one
		// legacy state copy) — the tick on 2026-11-16 must count them.
		when(jdbcTemplate.query(contains("FROM record"), any(RowMapper.class), eq(ASSIGNMENT.toString())))
			.thenReturn(List.of(LocalDate.parse("2026-11-15"), LocalDate.parse("2026-11-14")));

		recorder.recordHabitTick(errandId, 9L, proofPost, "Daily reading", 0, TICK_ONE);

		// 1 (today) + the 2-day run ending yesterday — never the fallback counter.
		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("completion"), eq(9L), argThat(
				(String s) -> s.contains("\"streak\":3") && s.contains("\"assignmentId\":\"" + ASSIGNMENT + "\"")),
				eq(java.sql.Timestamp.from(TICK_ONE)));
		// The proof product: the habit's title as name, the doer in authors, the
		// evidence post's product as a references link.
		verify(jdbcTemplate).update(contains("INSERT INTO product"), any(UUID.class), eq("[\"proof\"]"),
				eq("Daily reading"), isNull(), eq("[9]"),
				argThat((String r) -> r != null && r.contains(proofPost.toString())), eq("{}"),
				eq(java.sql.Timestamp.from(TICK_ONE)), eq(java.sql.Timestamp.from(TICK_ONE)));
	}

	@Test
	void theStreakResetsAfterAGap() {
		mapsResolve();
		// The last tick was two days before (2026-11-14) — the run ending
		// yesterday (2026-11-15) is broken.
		when(jdbcTemplate.query(contains("FROM record"), any(RowMapper.class), eq(ASSIGNMENT.toString())))
			.thenReturn(List.of(LocalDate.parse("2026-11-14")));

		recorder.recordHabitTick(errandId, 9L, proofPost, "Daily reading", 5, TICK_ONE);

		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("completion"), eq(9L),
				argThat((String s) -> s.contains("\"streak\":1")), eq(java.sql.Timestamp.from(TICK_ONE)));
	}

	@Test
	void aNullDoerYieldsEmptyAuthorsAndASystemRecord() {
		mapsResolve();
		when(jdbcTemplate.query(contains("FROM record"), any(RowMapper.class), eq(ASSIGNMENT.toString())))
			.thenReturn(List.of());

		recorder.recordHabitTick(errandId, null, proofPost, "Daily reading", 1, TICK_ONE);

		verify(jdbcTemplate).update(contains("INSERT INTO product"), any(UUID.class), eq("[\"proof\"]"),
				eq("Daily reading"), isNull(), eq("[]"),
				argThat((String r) -> r != null && r.contains(proofPost.toString())), eq("{}"),
				eq(java.sql.Timestamp.from(TICK_ONE)), eq(java.sql.Timestamp.from(TICK_ONE)));
		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("completion"), isNull(),
				argThat((String s) -> s.contains("\"streak\":1")), eq(java.sql.Timestamp.from(TICK_ONE)));
	}

	@Test
	void aSecondTickAppendsNewRowsAndNeverUpdates() {
		mapsResolve();
		when(jdbcTemplate.query(contains("FROM record"), any(RowMapper.class), eq(ASSIGNMENT.toString())))
			.thenReturn(List.of(DAY_ONE));
		Instant nextDay = TICK_ONE.plusSeconds(24 * 60 * 60);

		recorder.recordHabitTick(errandId, 9L, proofPost, "Daily reading", 1, TICK_ONE);
		recorder.recordHabitTick(errandId, 9L, proofPost, "Daily reading", 1, nextDay);

		// Append-only (P6/D8): a fresh proof product and a fresh completion record
		// per tick — no upserts, no updates.
		verify(jdbcTemplate, times(2)).update(contains("INSERT INTO product"), any(UUID.class), any(), any(), any(),
				any(), any(), any(), any(), any());
		verify(jdbcTemplate, times(2)).update(contains("INSERT INTO record"), any(UUID.class), any(), any(), any(),
				any());
		verify(jdbcTemplate, never()).update(contains("UPDATE"));
	}

}

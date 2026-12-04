package com.homework.seed.errand;

import com.homework.seed.SeedData.HabitSeed;
import com.homework.service.record.HabitStateRecorder;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for the HABIT errand streak-state seeding (refactor plan 6.1, slice 7): the
 * seeded initial streak is recorded as one append-only {@code state} record at seed time
 * (a system fact, the mirror shape, occurred on the seeded last-completion day).
 */
class ErrandHabitSeedingTest {

	private final HabitStateRecorder habitStateRecorder = mock(HabitStateRecorder.class);

	private final ErrandHabitSeeding seeding = new ErrandHabitSeeding(habitStateRecorder);

	private final LocalDate today = LocalDate.parse("2026-01-15");

	private final UUID errandId = UUID.randomUUID();

	@Test
	void seedsTheStreakAsOneStateRecord() {
		seeding.seed(errandId, today, new HabitSeed(3, 5, -2));

		Instant lastCompleted = today.minusDays(2).atStartOfDay(ZoneOffset.UTC).toInstant();
		// The seeded streak is recorded at seed time (a system fact, the mirror's shape,
		// occurred on the seeded last-completion day).
		verify(habitStateRecorder).recordHabitState(eq(errandId), isNull(), eq(3.0), eq(5), eq("state"), eq(false),
				eq(lastCompleted));
	}

	@Test
	void defaultsLastCompletionToTodayWhenOffsetAbsent() {
		seeding.seed(errandId, today, new HabitSeed(0, 0, null));

		verify(habitStateRecorder).recordHabitState(eq(errandId), isNull(), eq(0.0), eq(0), eq("state"), eq(false),
				eq(today.atStartOfDay(ZoneOffset.UTC).toInstant()));
	}

	@Test
	void doesNothingWhenHabitIsAbsent() {
		seeding.seed(errandId, today, null);
		verify(habitStateRecorder, never()).recordHabitState(any(UUID.class), any(), any(), any(), any(), anyBoolean(),
				any());
	}

}

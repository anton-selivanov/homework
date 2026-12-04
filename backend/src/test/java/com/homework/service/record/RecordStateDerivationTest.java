package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pure record-state derivation (the FE's {@code toErrandDetail} rules) — unit-tested
 * in isolation on derived facts, no database: the HABIT streak / reset rule, the QUIZ
 * take extraction, the checklist's newest-wins state, and the longest-run / UTC-day math.
 * The I/O wrapper {@link RecordStateReader} reads the facts from the record table and
 * hands them to these rules, so the derivation itself is testable without a schema.
 */
class RecordStateDerivationTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private static final Instant D11 = Instant.parse("2026-01-11T00:00:00Z");

	private static final Instant D12 = Instant.parse("2026-01-12T00:00:00Z");

	private static final Instant D13 = Instant.parse("2026-01-13T00:00:00Z");

	private static final LocalDate DAY13 = LocalDate.of(2026, 1, 13);

	/**
	 * A derivation fact from an event name, a details JSON body (or none), and a time.
	 */
	private static RecordStateReader.Fact fact(String event, String detailsJson, Instant occurred) {
		try {
			return new RecordStateReader.Fact(event,
					detailsJson == null ? MAPPER.createObjectNode() : MAPPER.readTree(detailsJson), occurred);
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void habitStateIsAbsentWithoutATick() {
		assertNull(RecordStateReader.habitState(List.of(), DAY13));
		// A `reset` (not a tick) and a fact-less `state` record are not ticks.
		assertNull(RecordStateReader.habitState(List.of(fact("reset", "{}", D13)), DAY13));
		assertNull(RecordStateReader.habitState(List.of(fact("state", "{}", D13)), DAY13));
	}

	@Test
	void habitStateTakesTheNewestTicksStreakElseScore() {
		RecordStateReader.HabitState withStreak = RecordStateReader
			.habitState(List.of(fact("state", "{\"streak\":5,\"score\":9}", D13)), DAY13);
		assertEquals(5, withStreak.currentStreak(), "the recorded streak wins over the score");

		RecordStateReader.HabitState withScore = RecordStateReader
			.habitState(List.of(fact("completion", "{\"score\":3}", D13)), DAY13);
		assertEquals(3, withScore.currentStreak(), "else the score is the streak");
	}

	@Test
	void habitStateLongestStreakIsTheLongestConsecutiveRunOrTheRecordedTotal() {
		// Three consecutive tick days → a run of three.
		RecordStateReader.HabitState streak = RecordStateReader.habitState(List.of(fact("state", "{\"streak\":3}", D13),
				fact("state", "{\"streak\":2}", D12), fact("state", "{\"streak\":1}", D11)), DAY13);
		assertEquals(3, streak.longestStreak());
		assertEquals(LocalDate.of(2026, 1, 13), streak.lastCompletedAt());
		assertTrue(streak.doneToday(), "the newest tick is today");

		// A recorded total beats the day run.
		RecordStateReader.HabitState withTotal = RecordStateReader
			.habitState(List.of(fact("state", "{\"streak\":1,\"total\":10}", D13)), DAY13);
		assertEquals(10, withTotal.longestStreak());
	}

	@Test
	void habitStateResetUnCompletesTheDay() {
		// A `reset` newer than the newest tick clears the done-today marker…
		RecordStateReader.HabitState reset = RecordStateReader.habitState(List
			.of(fact("reset", "{}", Instant.parse("2026-01-13T06:00:00Z")), fact("state", "{\"streak\":3}", D13)),
				DAY13);
		assertNull(reset.lastCompletedAt());
		assertFalse(reset.doneToday());

		// …but one older than the newest tick does not.
		RecordStateReader.HabitState kept = RecordStateReader
			.habitState(List.of(fact("state", "{\"streak\":3}", D13), fact("reset", "{}", D12)), DAY13);
		assertEquals(LocalDate.of(2026, 1, 13), kept.lastCompletedAt());
		assertTrue(kept.doneToday());
	}

	@Test
	void taskStateIsTheNewestStateRecordsAnswers() {
		assertEquals("[{\"id\":\"a\",\"done\":true}]",
				RecordStateReader.taskState(List.of(fact("state", "{\"answers\":[{\"id\":\"a\",\"done\":true}]}", D13),
						fact("state", "{\"answers\":[]}", D12))));

		// A state record without an answers array ends the search (newest-wins).
		assertNull(RecordStateReader
			.taskState(List.of(fact("state", "{}", D13), fact("state", "{\"answers\":[1,2]}", D12))));

		// Non-state records are skipped until the first state record.
		assertEquals("[2,3]", RecordStateReader.taskState(
				List.of(fact("completion", "{\"answers\":[1]}", D13), fact("state", "{\"answers\":[2,3]}", D12))));

		assertNull(RecordStateReader.taskState(List.of()));
	}

	@Test
	void submissionsAreTheScorePlusTotalFactsNewestFirst() {
		List<RecordStateReader.Submission> subs = RecordStateReader
			.submissionsOf(List.of(fact("completion", "{\"score\":0.5,\"total\":2,\"answers\":[\"x\"]}", D13),
					fact("state", "{\"streak\":3}", D12), // no score+total → not a take
					fact("state", "{\"score\":1.0,\"total\":1}", D11)));

		assertEquals(2, subs.size());
		assertEquals(0.5, subs.get(0).score());
		assertEquals(2, subs.get(0).total());
		assertEquals("[\"x\"]", subs.get(0).answersJson());
		assertEquals(1.0, subs.get(1).score());
		assertNull(subs.get(1).answersJson(), "no answers → a null answersJson");

		assertTrue(RecordStateReader.submissionsOf(List.of()).isEmpty());
	}

	@Test
	void longestRunCountsConsecutiveDays() {
		assertEquals(0, RecordStateReader.longestRun(Set.of()));
		assertEquals(1, RecordStateReader.longestRun(Set.of(LocalDate.of(2026, 1, 1))));
		assertEquals(3, RecordStateReader
			.longestRun(Set.of(LocalDate.of(2026, 1, 11), LocalDate.of(2026, 1, 12), LocalDate.of(2026, 1, 13))));
		// A gap breaks the run.
		assertEquals(1, RecordStateReader.longestRun(Set.of(LocalDate.of(2026, 1, 11), LocalDate.of(2026, 1, 13))));
		// Two runs of two → the longest is two.
		assertEquals(2, RecordStateReader.longestRun(Set.of(LocalDate.of(2026, 1, 11), LocalDate.of(2026, 1, 12),
				LocalDate.of(2026, 1, 14), LocalDate.of(2026, 1, 15))));
	}

	@Test
	void utcDayIsTheInstantUtcDateOrNullSafe() {
		assertNull(RecordStateReader.utcDay(null));
		assertEquals(LocalDate.of(2026, 1, 13), RecordStateReader.utcDay(D13));
	}

}

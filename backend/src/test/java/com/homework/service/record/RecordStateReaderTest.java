package com.homework.service.record;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.service.record.RecordStateReader.Fact;
import com.homework.service.record.RecordStateReader.HabitState;
import com.homework.service.record.RecordStateReader.Submission;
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
 * Pins the record-model state derivation rules (the FE's {@code toErrandDetail} rules,
 * now on the backend): the checklist's newest-wins state, the QUIZ take facts, and the
 * HABIT streak boundaries — the current streak from the newest tick, the longest run
 * broken by a day gap, the recorded {@code total} carrying the longest, the {@code reset}
 * un-completing its day (only when newer than the newest tick), and the done-today
 * marker.
 *
 * <p>
 * These are the pure {@link RecordStateReader} derivation methods (newest-first facts in,
 * state out) — no database access, so the rules are testable in isolation from the
 * record/assignment I/O that feeds them.
 */
class RecordStateReaderTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	/**
	 * A derivation fact (the newest-first list order the readers expect).
	 */
	private static Fact fact(String event, String detailsJson, Instant occurred) {
		JsonNode details;
		try {
			details = MAPPER.readTree(detailsJson);
		}
		catch (Exception e) {
			throw new IllegalStateException(e);
		}
		return new Fact(event, details, occurred);
	}

	private static Instant at(String isoUtc) {
		return Instant.parse(isoUtc);
	}

	// ------------------------------------------------------------------
	// The SIMPLE checklist state (newest-wins)
	// ------------------------------------------------------------------

	@Test
	void theNewestStateRecordCarriesTheCurrentTaskState() {
		List<Fact> facts = List.of(
				fact(RecordEvents.STATE, "{\"answers\":[{\"proofId\":\"b\"}]}", at("2026-01-05T10:00:00Z")),
				fact(RecordEvents.STATE, "{\"answers\":[{\"proofId\":\"a\"}]}", at("2026-01-04T10:00:00Z")));

		assertEquals("[{\"proofId\":\"b\"}]", RecordStateReader.taskState(facts));
	}

	@Test
	void aStateRecordWithoutAnswersIsStillTheCurrentState() {
		// The newest state record is the current state even when it carries no answers
		// (the checklist degrades to all not-done) — an older answers array is stale.
		List<Fact> facts = List.of(fact(RecordEvents.STATE, "{}", at("2026-01-05T10:00:00Z")),
				fact(RecordEvents.STATE, "{\"answers\":[1]}", at("2026-01-04T10:00:00Z")));

		assertNull(RecordStateReader.taskState(facts));
	}

	@Test
	void nonStateFactsAreSkippedUntilAStateRecord() {
		List<Fact> facts = List.of(
				fact(RecordEvents.SUBMISSION, "{\"score\":1.0,\"total\":1}", at("2026-01-06T10:00:00Z")),
				fact(RecordEvents.STATE, "{\"answers\":[\"x\"]}", at("2026-01-05T10:00:00Z")));

		assertEquals("[\"x\"]", RecordStateReader.taskState(facts));
	}

	@Test
	void noStateRecordMeansNoTaskState() {
		List<Fact> facts = List
			.of(fact(RecordEvents.SUBMISSION, "{\"score\":1.0,\"total\":1}", at("2026-01-06T10:00:00Z")));

		assertNull(RecordStateReader.taskState(facts));
	}

	// ------------------------------------------------------------------
	// The QUIZ takes
	// ------------------------------------------------------------------

	@Test
	void submissionsAreTheScoreAndTotalFactsNewestFirst() {
		List<Fact> facts = List.of(
				fact(RecordEvents.SUBMISSION, "{\"score\":0.5,\"total\":2,\"answers\":[\"a\",\"b\"]}",
						at("2026-01-05T10:00:00Z")),
				fact(RecordEvents.SUBMISSION, "{\"score\":1.0,\"total\":1}", at("2026-01-04T10:00:00Z")));

		List<Submission> subs = RecordStateReader.submissionsOf(facts);

		assertEquals(2, subs.size());
		assertEquals(0.5, subs.get(0).score());
		assertEquals(2, subs.get(0).total());
		assertEquals("[\"a\",\"b\"]", subs.get(0).answersJson());
		assertEquals(1.0, subs.get(1).score());
		assertNull(subs.get(1).answersJson(), "a take without an answers array carries none");
	}

	@Test
	void stateAndTickFactsAreNotSubmissions() {
		List<Fact> facts = List.of(fact(RecordEvents.STATE, "{\"streak\":3}", at("2026-01-06T10:00:00Z")),
				fact(RecordEvents.SUBMISSION, "{\"score\":1.0,\"total\":1}", at("2026-01-05T10:00:00Z")));

		List<Submission> subs = RecordStateReader.submissionsOf(facts);

		assertEquals(1, subs.size());
		assertEquals(1.0, subs.get(0).score());
	}

	// ------------------------------------------------------------------
	// The HABIT streak state
	// ------------------------------------------------------------------

	@Test
	void noTicksMeansNoHabitState() {
		List<Fact> facts = List
			.of(fact(RecordEvents.SUBMISSION, "{\"score\":1.0,\"total\":1}", at("2026-01-05T10:00:00Z")));

		assertNull(RecordStateReader.habitState(facts, LocalDate.of(2026, 1, 7)));
	}

	@Test
	void theCurrentStreakComesFromTheNewestTick() {
		List<Fact> facts = List.of(fact(RecordEvents.COMPLETION, "{\"streak\":4}", at("2026-01-04T10:00:00Z")),
				fact(RecordEvents.COMPLETION, "{\"streak\":3}", at("2026-01-03T10:00:00Z")));

		HabitState state = RecordStateReader.habitState(facts, LocalDate.of(2026, 1, 5));

		assertEquals(4, state.currentStreak());
		assertEquals(2, state.longestStreak(), "two consecutive tick days run to two");
		assertEquals(LocalDate.of(2026, 1, 4), state.lastCompletedAt());
		assertFalse(state.doneToday());
	}

	@Test
	void theCurrentStreakFallsBackToScoreWhenStreakIsAbsent() {
		List<Fact> facts = List.of(fact(RecordEvents.STATE, "{\"score\":2}", at("2026-01-04T10:00:00Z")));

		HabitState state = RecordStateReader.habitState(facts, LocalDate.of(2026, 1, 5));

		assertEquals(2, state.currentStreak());
	}

	@Test
	void aDayGapBreaksTheLongestRun() {
		// Jan 1, Jan 2, (gap), Jan 4, Jan 5 — the longest consecutive run is two.
		List<Fact> facts = List.of(fact(RecordEvents.COMPLETION, "{\"streak\":4}", at("2026-01-05T10:00:00Z")),
				fact(RecordEvents.COMPLETION, "{\"streak\":3}", at("2026-01-04T10:00:00Z")),
				fact(RecordEvents.COMPLETION, "{\"streak\":2}", at("2026-01-02T10:00:00Z")),
				fact(RecordEvents.COMPLETION, "{\"streak\":1}", at("2026-01-01T10:00:00Z")));

		HabitState state = RecordStateReader.habitState(facts, LocalDate.of(2026, 1, 10));

		assertEquals(2, state.longestStreak());
	}

	@Test
	void aRecordedTotalCarriesTheLongestEvenWithoutConsecutiveDays() {
		List<Fact> facts = List.of(
				fact(RecordEvents.COMPLETION, "{\"streak\":2,\"total\":5}", at("2026-01-05T10:00:00Z")),
				fact(RecordEvents.COMPLETION, "{\"streak\":1,\"total\":1}", at("2026-01-01T10:00:00Z")));

		HabitState state = RecordStateReader.habitState(facts, LocalDate.of(2026, 1, 10));

		assertEquals(2, state.currentStreak());
		assertEquals(5, state.longestStreak(), "the recorder's own total wins over the derived run");
	}

	@Test
	void aResetNewerThanTheNewestTickUncompletesTheDay() {
		List<Fact> facts = List.of(fact(RecordEvents.RESET, "{}", at("2026-01-05T20:00:00Z")),
				fact(RecordEvents.COMPLETION, "{\"streak\":1}", at("2026-01-05T10:00:00Z")));

		HabitState state = RecordStateReader.habitState(facts, LocalDate.of(2026, 1, 5));

		assertNull(state.lastCompletedAt(), "the reset clears the last-completion day");
		assertFalse(state.doneToday(), "the reset un-completes today");
	}

	@Test
	void aResetOlderThanTheNewestTickKeepsDoneToday() {
		List<Fact> facts = List.of(fact(RecordEvents.COMPLETION, "{\"streak\":2}", at("2026-01-05T20:00:00Z")),
				fact(RecordEvents.RESET, "{}", at("2026-01-05T10:00:00Z")),
				fact(RecordEvents.COMPLETION, "{\"streak\":1}", at("2026-01-04T10:00:00Z")));

		HabitState state = RecordStateReader.habitState(facts, LocalDate.of(2026, 1, 5));

		assertEquals(LocalDate.of(2026, 1, 5), state.lastCompletedAt());
		assertTrue(state.doneToday());
	}

	@Test
	void doneTodayRequiresTheNewestTickToBeToday() {
		List<Fact> facts = List.of(fact(RecordEvents.COMPLETION, "{\"streak\":1}", at("2026-01-04T10:00:00Z")));

		HabitState state = RecordStateReader.habitState(facts, LocalDate.of(2026, 1, 5));

		assertEquals(LocalDate.of(2026, 1, 4), state.lastCompletedAt());
		assertFalse(state.doneToday());
	}

	@Test
	void theLongestRunCountsConsecutiveDays() {
		assertEquals(0, RecordStateReader.longestRun(Set.of()), "an empty set has no run");
		assertEquals(3, RecordStateReader
			.longestRun(Set.of(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2), LocalDate.of(2026, 1, 3))));
		assertEquals(2, RecordStateReader
			.longestRun(Set.of(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 3), LocalDate.of(2026, 1, 4))));
	}

}

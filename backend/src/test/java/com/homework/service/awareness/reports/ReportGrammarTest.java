package com.homework.service.awareness.reports;

import com.homework.dto.errand.ErrandTaskResponse;
import com.homework.carrier.Errand;
import com.homework.service.record.RecordStateReader;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the pure (dependency-free) report mechanism: the {@link ReportGrammar}
 * marker grammar and the {@link ReportRenderer} per-kind content builders (SIMPLE
 * checklist, QUIZ attempts, HABIT streak).
 */
class ReportGrammarTest {

	private final UUID errandId = UUID.randomUUID();

	private final UUID taskId1 = UUID.randomUUID();

	private final UUID taskId2 = UUID.randomUUID();

	private final UUID proofId = UUID.randomUUID();

	private static Errand errand(UUID id, String title) {
		Errand errand = new Errand();
		errand.setId(id);
		errand.setTitle(title);
		return errand;
	}

	private static RecordStateReader.Submission submission(double score, int count, Instant at) {
		return new RecordStateReader.Submission(at, score, count, null);
	}

	@Test
	void markerRoundTripsTheErrandId() {
		String marker = ReportGrammar.markerFor(errandId);
		assertTrue(ReportGrammar.isReportPost(marker + "\n## body"));
		assertEquals(errandId, ReportGrammar.reportErrandId(marker + "\n## body"));

		assertFalse(ReportGrammar.isReportPost("an ordinary post"));
		assertNull(ReportGrammar.reportErrandId("an ordinary post"));
	}

	@Test
	void simpleReportListsTheChecklistAndDoneCount() {
		String content = ReportRenderer.buildSimpleContent(errand(errandId, "Chores"),
				List.of(new ErrandTaskResponse(taskId1, "wash", true, null, null),
						new ErrandTaskResponse(taskId2, "dishes", false, null, null)));

		assertTrue(content.startsWith(ReportGrammar.markerFor(errandId)));
		assertTrue(content.contains("1 of 2 done (50%) — [Errand](/errands/" + errandId + ")\n"));
		assertTrue(content.contains("- [x] wash\n"));
		assertTrue(content.contains("- [ ] dishes\n"));
	}

	@Test
	void simpleReportHandlesNoTasks() {
		String content = ReportRenderer.buildSimpleContent(errand(errandId, "Chores"), List.of());
		assertTrue(content.contains("0 of 0 done (0%) — [Errand](/errands/" + errandId + ")\n"));
		assertTrue(content.contains("_No tasks yet._\n"));
	}

	@Test
	void simpleReportUsesWeightedProgress() {
		String content = ReportRenderer.buildSimpleContent(errand(errandId, "Chores"),
				List.of(new ErrandTaskResponse(taskId1, "big", true, 3, null),
						new ErrandTaskResponse(taskId2, "small", false, 1, null)));

		assertTrue(content.contains("1 of 2 done (75%) — [Errand](/errands/" + errandId + ")\n"));
	}

	@Test
	void simpleReportShowsPerTaskProofLinks() {
		String content = ReportRenderer.buildSimpleContent(errand(errandId, "Chores"),
				List.of(new ErrandTaskResponse(taskId1, "wash", true, null, proofId)));

		assertTrue(content.contains("- [x] wash — [Proof](/posts/" + proofId + ")\n"));
	}

	@Test
	void quizReportSummarizesLatestAndBestScores() {
		List<RecordStateReader.Submission> submissions = List.of(
				submission(0.75, 5, Instant.parse("2024-01-15T14:30:00Z")),
				submission(0.5, 5, Instant.parse("2024-01-10T09:12:00Z")),
				submission(1.0, 4, Instant.parse("2024-01-05T00:00:00Z")));

		String content = ReportRenderer.buildQuizContent(errand(errandId, "Quiz"), submissions);

		assertTrue(content.startsWith(ReportGrammar.markerFor(errandId)));
		assertTrue(content.contains("## [Errand](/errands/" + errandId + ") stats"));
		assertTrue(content.contains("Latest: 75%\n\n"));
		assertTrue(content.contains("5 question(s)\n\n"));
		assertTrue(content.contains("Best: 100%\n\n"));
		assertTrue(content.contains("- 2024-01-15 — 75% (5 questions)"));
		assertTrue(content.contains("- 2024-01-05 — 100% (4 questions)"));
		assertTrue(content.contains("3 attempt(s)\n"));
	}

	@Test
	void quizReportCapsTheAttemptList() {
		Instant base = Instant.parse("2024-01-01T00:00:00Z");
		List<RecordStateReader.Submission> submissions = java.util.stream.IntStream.range(0, 7)
			.mapToObj(i -> submission(0.5, 5, base.plusSeconds(86_400L * i)))
			.toList();

		String content = ReportRenderer.buildQuizContent(errand(errandId, "Quiz"), submissions);

		assertTrue(content.contains("… 2 earlier"));
		assertTrue(content.contains("7 attempt(s)\n"));
	}

	@Test
	void quizReportHandlesNoSubmissions() {
		String content = ReportRenderer.buildQuizContent(errand(errandId, "Quiz"), List.of());
		assertTrue(content.contains("_No submissions yet._\n"));
	}

	@Test
	void habitReportShowsTheStreakSummary() {
		RecordStateReader.HabitState state = new RecordStateReader.HabitState(7, 12, LocalDate.of(2024, 1, 15), true);

		String content = ReportRenderer.buildHabitContent(errand(errandId, "Morning Run"), state, null);

		assertTrue(content.startsWith(ReportGrammar.markerFor(errandId)));
		assertTrue(content.contains("## [Errand](/errands/" + errandId + ") stats"));
		assertTrue(content.contains("Streak: 7 day(s) · Best: 12 day(s) · Last: 2024-01-15"));
	}

	@Test
	void habitReportShowsANeverCompletedStateAsZero() {
		String content = ReportRenderer.buildHabitContent(errand(errandId, "Morning Run"), null, null);
		assertTrue(content.contains("Streak: 0 day(s) · Best: 0 day(s)"));
	}

}

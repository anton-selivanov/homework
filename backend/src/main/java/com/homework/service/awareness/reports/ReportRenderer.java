package com.homework.service.awareness.reports;

import com.homework.dto.errand.ErrandTaskResponse;
import com.homework.carrier.Errand;
import com.homework.service.errand.TaskProgress;
import com.homework.service.record.RecordStateReader;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Renders the human-readable body of an errand auto-report (the marker itself is added by
 * {@link ReportGrammar#markerFor(long)}). Pure and stateless; the weighted-progress rule
 * is shared via {@code TaskProgress}.
 *
 * <p>
 * Split out of the former single {@code ReportGrammar} class so that the marker/proof
 * <em>grammar</em> ({@link ReportGrammar}) — shared by the report index and the mapper —
 * stays free of entity references, while the per-kind report bodies (SIMPLE checklist,
 * QUIZ attempts, HABIT streak) live here.
 */
public final class ReportRenderer {

	private ReportRenderer() {
	}

	/**
	 * Builds a SIMPLE errand's report body: the marker, a visible smartlink to the
	 * errand, the checklist (checked/unchecked), and a done-count summary line.
	 */
	public static String buildSimpleContent(Errand errand, List<ErrandTaskResponse> tasks) {
		long total = tasks == null ? 0 : tasks.size();
		long done = tasks == null ? 0 : tasks.stream().filter(t -> Boolean.TRUE.equals(t.done())).count();
		long totalWeight = tasks == null ? 0 : tasks.stream().mapToLong(t -> TaskProgress.weightOf(t.weight())).sum();
		long doneWeight = tasks == null ? 0
				: tasks.stream()
					.filter(t -> Boolean.TRUE.equals(t.done()))
					.mapToLong(t -> TaskProgress.weightOf(t.weight()))
					.sum();
		int pct = TaskProgress.percent(doneWeight, totalWeight);
		StringBuilder sb = new StringBuilder();
		sb.append(ReportGrammar.markerFor(errand.getId())).append('\n');
		appendMeta(sb, errand);
		sb.append(done)
			.append(" of ")
			.append(total)
			.append(" done (")
			.append(pct)
			.append("%) — [Errand](/errands/")
			.append(errand.getId())
			.append(")\n\n");
		if (total == 0) {
			sb.append("_No tasks yet._\n");
		}
		else {
			for (ErrandTaskResponse task : tasks) {
				sb.append("- [").append(Boolean.TRUE.equals(task.done()) ? "x" : " ").append("] ").append(task.text());
				if (task.proofId() != null) {
					sb.append(" — [Proof](/posts/").append(task.proofId()).append(")");
				}
				sb.append('\n');
			}
		}
		return sb.toString();
	}

	/**
	 * Builds a QUIZ errand's report body: the marker, a smartlink, the latest + best
	 * score, and the recent attempts (newest first, capped for readability).
	 * @param submissions the errand's submissions, newest first (or empty for none)
	 */
	public static String buildQuizContent(Errand errand, List<RecordStateReader.Submission> submissions) {
		StringBuilder sb = new StringBuilder();
		appendHeading(sb, errand);
		if (submissions == null || submissions.isEmpty()) {
			sb.append("_No submissions yet._\n");
			return sb.toString();
		}
		RecordStateReader.Submission latest = submissions.get(0);
		double best = submissions.stream().mapToDouble(RecordStateReader.Submission::score).max().orElse(0.0);
		sb.append("Latest: ")
			.append(pct(latest.score()))
			.append("\n\n")
			.append(latest.total())
			.append(" question(s)\n\n")
			.append("Best: ")
			.append(pct(best))
			.append("\n\n");
		sb.append(submissions.size()).append(" attempt(s)\n");
		int shown = Math.min(5, submissions.size());
		for (int i = 0; i < shown; i++) {
			RecordStateReader.Submission s = submissions.get(i);
			sb.append("- ")
				.append(day(s.submittedAt()))
				.append(" — ")
				.append(pct(s.score()))
				.append(" (")
				.append(s.total())
				.append(" questions)\n");
		}
		if (submissions.size() > shown) {
			sb.append("- … ").append(submissions.size() - shown).append(" earlier\n");
		}
		return sb.toString();
	}

	/**
	 * Builds a HABIT errand's report body: the marker, a smartlink, and the streak
	 * summary (current, best, last day). The streak state is the record model's habit
	 * view (derived from the tick records via {@link RecordStateReader}); a fresh habit
	 * (no ticks yet) degrades to the zero state.
	 * @param state the habit state, or {@code null} when it has never been completed
	 */
	public static String buildHabitContent(Errand errand, RecordStateReader.HabitState state, UUID proofPostId) {
		StringBuilder sb = new StringBuilder();
		appendHeading(sb, errand);
		appendMeta(sb, errand);
		int current = state == null ? 0 : state.currentStreak();
		int longest = state == null ? 0 : state.longestStreak();
		sb.append("Streak: ").append(current).append(" day(s) · Best: ").append(longest).append(" day(s)");
		if (state != null && state.lastCompletedAt() != null) {
			sb.append(" · Last: ").append(state.lastCompletedAt());
		}
		sb.append("\n\n");
		if (proofPostId != null) {
			sb.append(ReportGrammar.proofLinkFor(proofPostId)).append('\n');
		}
		return sb.toString();
	}

	/** The invisible marker + the visible "Errand report" heading with a smartlink. */
	private static void appendHeading(StringBuilder sb, Errand errand) {
		sb.append(ReportGrammar.markerFor(errand.getId())).append('\n');
		sb.append("## [Errand](/errands/").append(errand.getId()).append(") stats\n\n");
	}

	/** Appends optional metadata (description, due date) after the heading or marker. */
	public static void appendMeta(StringBuilder sb, Errand errand) {
		boolean any = false;
		if (errand.getContent() != null && !errand.getContent().isBlank()) {
			sb.append(errand.getContent()).append("\n\n");
			any = true;
		}
		if (errand.getDueAt() != null) {
			sb.append("Due: ").append(day(errand.getDueAt())).append("\n\n");
			any = true;
		}
		if (!any) {
			sb.append('\n');
		}
	}

	private static String pct(double score0to1) {
		return Math.round(score0to1 * 100) + "%";
	}

	private static String day(Instant instant) {
		return instant == null ? "?" : instant.atZone(ZoneOffset.UTC).toLocalDate().toString();
	}

}

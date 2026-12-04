package com.homework.service.errand;

import com.homework.dto.errand.ErrandHabitResponse;
import com.homework.dto.errand.ErrandQuizResponse;
import com.homework.dto.errand.ErrandTaskResponse;
import com.homework.carrier.ErrandKind;

import java.util.List;

/**
 * The single source of truth for an errand's {@code progress} value and the SIMPLE
 * task-progress math behind it: how a task's {@code weight} defaults when absent or
 * non-positive, how done/total weights combine into a fraction (and its percent form for
 * display), and the per-kind rule for the whole errand.
 *
 * <p>
 * Shared by the two places that render that rule — the API {@code progress} field (the
 * {@code ErrandMapper} expression) and the errand auto-report body
 * ({@code ReportRenderer.buildSimpleContent}) — so the renderings can never drift.
 * Stateless and dependency-free (no Spring), safe to call from anywhere.
 */
public final class TaskProgress {

	private TaskProgress() {
	}

	/**
	 * The {@code [0,1]} progress of an errand from its kind's sub-resources:
	 * <ul>
	 * <li>QUIZ — the latest submission's score (0.0 when none);</li>
	 * <li>HABIT — 1.0 when done today, else 0.0;</li>
	 * <li>SIMPLE — the weighted completion fraction (0.0 when there are no tasks).</li>
	 * </ul>
	 */
	public static double progressOf(ErrandKind kind, List<ErrandTaskResponse> tasks, ErrandQuizResponse quiz,
			ErrandHabitResponse habit) {
		if (kind == ErrandKind.QUIZ) {
			if (quiz != null && quiz.lastSubmission() != null && quiz.lastSubmission().score() != null) {
				return quiz.lastSubmission().score();
			}
			return 0.0;
		}
		if (kind == ErrandKind.HABIT) {
			if (habit != null && Boolean.TRUE.equals(habit.doneToday())) {
				return 1.0;
			}
			return 0.0;
		}
		// SIMPLE: weighted completion — a task with no weight counts as 1.
		if (tasks == null || tasks.isEmpty()) {
			return 0.0;
		}
		long totalWeight = tasks.stream().mapToLong(t -> weightOf(t.weight())).sum();
		long doneWeight = tasks.stream()
			.filter(t -> Boolean.TRUE.equals(t.done()))
			.mapToLong(t -> weightOf(t.weight()))
			.sum();
		return fraction(doneWeight, totalWeight);
	}

	/** A task's weight for progress; a missing or non-positive weight counts as 1. */
	public static long weightOf(Integer weight) {
		return weight != null && weight > 0 ? weight : 1L;
	}

	/**
	 * The done/total weight fraction in {@code [0,1]}; {@code 0.0} when there is no
	 * weight.
	 */
	public static double fraction(long doneWeight, long totalWeight) {
		return totalWeight == 0 ? 0.0 : (double) doneWeight / totalWeight;
	}

	/** The {@code [0,100]} percent form of {@link #fraction} for display. */
	public static int percent(long doneWeight, long totalWeight) {
		return totalWeight == 0 ? 0 : (int) (doneWeight * 100 / totalWeight);
	}

}

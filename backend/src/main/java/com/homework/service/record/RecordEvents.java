package com.homework.service.record;

/**
 * The record model's event vocabulary — the single code-level source of truth for the
 * {@code record.event} names the write-time recorders emit and the state reads filter on
 * (the same rule the audit trail applies to its {@code AuditAction} names). Because the
 * writers ({@code HabitRecorder}, {@code SubmitRecorder}, {@code TaskStateRecorder},
 * {@code HabitStateRecorder}) and the readers ({@code RecordStateReader}) both reference
 * these constants, a writer and a reader can never drift apart.
 */
public final class RecordEvents {

	private RecordEvents() {
	}

	/** The SIMPLE checklist's current state — a fresh append-only record per mutation. */
	public static final String STATE = "state";

	/**
	 * The HABIT "done today" un-completion — its own event, so it never extends the
	 * streak.
	 */
	public static final String RESET = "reset";

	/** A HABIT tick (the completion fact + the derived streak). */
	public static final String COMPLETION = "completion";

	/** A QUIZ take (score / total / per-question answers). */
	public static final String SUBMISSION = "submission";

	/**
	 * The record events that carry a habit tick's day (the live {@code completion} and
	 * the seeded {@code state}) — the {@code event IN (...)} clause the streak derivation
	 * uses.
	 */
	public static final String TICK_EVENTS = "('" + COMPLETION + "','" + STATE + "')";

}

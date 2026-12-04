package com.homework.productkinds;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The governed {@code specs} for the {@code task} kind (see {@code docs/DATA_MODEL.md}
 * §4.2, §5.2): one SIMPLE checklist item under a {@code task-do} assignment — its
 * {@code weight} (the task's share of the errand's progress; missing/non-positive counts
 * as 1) and its {@code order} in the checklist.
 *
 * <p>
 * The per-task mutable state (the {@code done} flag, the linked proof post) is
 * <em>not</em> a specs field: it lives on the assignment's append-only {@code record}
 * rows (P6 — structure in product, state in record), reassembled by the detail read.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TaskSpec(Integer weight, Integer order) {

	/**
	 * A plain, equal-weight, unordered task (both fields optional — requiredness is
	 * per-kind, D17).
	 */
	public static TaskSpec defaults() {
		return new TaskSpec(null, null);
	}

}

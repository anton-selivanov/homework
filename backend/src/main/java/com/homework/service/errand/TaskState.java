package com.homework.service.errand;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

/**
 * One entry of a SIMPLE errand's per-task state, stored as JSON in the errand's single
 * progress row's {@code answers} column (one entry per task: its {@code done} flag and an
 * optional proof post id). This mirrors how a QUIZ errand stores its per-question answers
 * in that same column — many sub-items in one instance row — so a SIMPLE errand no longer
 * carries {@code done}/{@code proof_id} columns on its {@code task} rows.
 *
 * <p>
 * The public shape is unchanged: {@link com.homework.dto.errand.ErrandTaskResponse} still
 * exposes {@code done}/{@code proofId}; they are simply assembled from this state here
 * rather than read off the task row.
 */
public record TaskState(UUID id, Boolean done, UUID proofId) {

	private static final TypeReference<List<TaskState>> LIST_TYPE = new TypeReference<>() {
	};

	/**
	 * Parses the stored {@code answers} JSON into task states (null/blank → empty list).
	 * A corrupt value is a real error and surfaces as a 500 via the global handler rather
	 * than being silently coerced.
	 */
	public static List<TaskState> parse(String answersJson, ObjectMapper om) {
		if (answersJson == null || answersJson.isBlank()) {
			return List.of();
		}
		try {
			List<TaskState> states = om.readValue(answersJson, LIST_TYPE);
			return states == null ? List.of() : states;
		}
		catch (JsonProcessingException e) {
			throw new IllegalStateException("Corrupt SIMPLE task-state JSON: " + answersJson, e);
		}
	}

	/** Serializes task states to the {@code answers} JSON (null → empty list). */
	public static String write(List<TaskState> states, ObjectMapper om) {
		try {
			return om.writeValueAsString(states == null ? List.of() : states);
		}
		catch (JsonProcessingException e) {
			throw new IllegalStateException("Could not serialize SIMPLE task-state", e);
		}
	}
}

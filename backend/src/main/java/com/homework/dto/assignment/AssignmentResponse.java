package com.homework.dto.assignment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Assignment;
import com.homework.util.Json;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Read response for one {@code assignment} row (table 3 of the 5-table model, see
 * {@code docs/DATA_MODEL.md} §4.3).
 *
 * <p>
 * The JSONB sections arrive as the shapes the client consumes: {@code kinds} and
 * {@code authors} as id lists, {@code references} (product ids) and {@code specs} as raw
 * JSON (the per-kind flesh stays raw here — kind-typed validation is the registry's job
 * on the write path). {@code name} is null when the row has none; the raw-JSON sections
 * are null when the row stores none (or stores something malformed — see
 * {@link #from(Assignment, ObjectMapper, Long)}).
 *
 * <p>
 * {@code legacyId} (a wire-contract field the frontend navigates and deletes by) is the
 * ticket's base product id — the row's own base row, resolved from the ticket's
 * {@code references.base} (null when the row has no base link). Today it is the row's own
 * id — the product UUID <em>is</em> the content id.
 */
public record AssignmentResponse(UUID id, UUID legacyId, List<String> kinds, String name, List<Long> authors,
		JsonNode references, Long assignee, JsonNode specs, Instant created, Instant updated) {

	/**
	 * Maps one stored row to its response.
	 *
	 * <p>
	 * Reads are deliberately tolerant: a missing or malformed JSONB section maps to
	 * {@code null} instead of failing the whole list — layered integrity (D22) puts the
	 * type-safety net on the write path and on the test seed, so a stray row can never
	 * take the assignment list down with it.
	 */
	public static AssignmentResponse from(Assignment a, ObjectMapper mapper, UUID legacyId) {
		return new AssignmentResponse(a.getId(), legacyId, Json.textList(mapper, a.getKinds()), a.getName(),
				Json.longList(mapper, a.getAuthors()), Json.object(mapper, a.getReferences()), a.getAssignee(),
				Json.object(mapper, a.getSpecs()), a.getCreated(), a.getUpdated());
	}

}

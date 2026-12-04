package com.homework.dto.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Record;
import com.homework.carrier.User;
import com.homework.util.Json;

import java.time.Instant;
import java.util.UUID;

/**
 * One audit-trail entry for the admin log view (the append-only {@code record} row): the
 * acting user's username and role (both {@code null} when the event has no linked user,
 * e.g. a failed login for an unknown user), the audited action, the human-readable
 * details, and when it happened.
 */
public record AuditLogResponse(UUID id, String username, String role, String action, String details,
		Instant timestamp) {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	/**
	 * Maps the record row to its response: the event is the audited action, the typed
	 * actor edge (a materialized account, or none) carries the username and role, and the
	 * details are the entry's audit note.
	 */
	public static AuditLogResponse from(Record record, User actor) {
		String username = actor != null ? actor.getUsername() : null;
		String role = actor != null && actor.getRole() != null ? actor.getRole().name() : null;
		return new AuditLogResponse(record.getId(), username, role, record.getEvent(), note(record.getDetails()),
				record.getOccurred());
	}

	/**
	 * The human-readable details: the shared note shape's {@code note} text, or the raw
	 * details verbatim when the entry is structured; {@code null} when the entry has none
	 * at all.
	 */
	private static String note(String details) {
		if (details == null || details.isBlank()) {
			return null;
		}
		JsonNode node = Json.object(MAPPER, details);
		if (node != null && node.isObject() && node.hasNonNull("note") && node.get("note").isTextual()) {
			return node.get("note").asText();
		}
		// Free text (or a structured entry with no note) — the raw string is the display
		// text (as before).
		return details;
	}
}

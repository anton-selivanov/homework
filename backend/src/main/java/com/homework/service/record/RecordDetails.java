package com.homework.service.record;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The {@code record.details} shapes shared by the write-time recorders (this package's
 * {@code *Writer}/{@code *Recorder} classes): one mapping, so every recorder writes the
 * same detail shape the read side parses (the same rule the product/assignment write
 * paths apply to their shared upserts).
 */
public final class RecordDetails {

	private RecordDetails() {

	}

	/**
	 * The {@code details} for an audit entry: the free text as-is when it is a JSON
	 * object (the audit trail's structured entries), else wrapped as {@code {"note":
	 * "…"}}; {@code null} when the entry has no details at all.
	 */
	public static String noteDetails(ObjectMapper mapper, String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			JsonNode node = mapper.readTree(raw);
			return node.isObject() ? node.toString() : mapper.createObjectNode().put("note", raw).toString();
		}
		catch (Exception e) {
			return mapper.createObjectNode().put("note", raw).toString();
		}
	}

}

package com.homework.dto.record;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Record;
import com.homework.util.Json;

import java.time.Instant;
import java.util.UUID;

/**
 * Read response for one {@code record} row (table 4 of the 5-table model, see
 * {@code docs/DATA_MODEL.md} §4.4).
 *
 * <p>
 * {@code event} is the fact name ({@code score} / {@code submission} / {@code completion}
 * / …), {@code actor} the person id (null for system events), and {@code details} the raw
 * JSON fact — its per-event shape stays raw here (append-only, P6: records are never
 * mutated after creation).
 */
public record RecordResponse(UUID id, String event, Long actor, JsonNode details, Instant occurred) {

	/**
	 * Maps one stored row to its response.
	 *
	 * <p>
	 * Reads are deliberately tolerant: a missing or malformed {@code details} JSONB maps
	 * to {@code null} instead of failing the whole list — a stray hand-written row can
	 * never take the record list down with it.
	 */
	public static RecordResponse from(Record r, ObjectMapper mapper) {
		return new RecordResponse(r.getId(), r.getEvent(), r.getActor(), Json.object(mapper, r.getDetails()),
				r.getOccurred());
	}

}

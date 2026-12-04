package com.homework.productkinds;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;

/**
 * The governed {@code specs} for the {@code occasion} kind (see
 * {@code docs/DATA_MODEL.md} §4.2): {@code { start, end, allDay, color, location, rrule
 * }}. Timestamps are app-convention ISO-8601 UTC (the app serializes with JavaTimeModule
 * + the lenient {@code InstantDeserializer}).
 *
 * <p>
 * {@code start} is the one required field (an occasion without a start makes no sense);
 * {@code end} may equal {@code start} for a point-in-time event, and {@code allDay} /
 * {@code rrule} are forward-compatible (recurrence is not modelled yet).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OccasionSpec(@SpecRequired Instant start, Instant end, boolean allDay, String color, String location,
		String rrule) {

	/**
	 * The default occasion spec: an all-day-less point with no color/location/recurrence.
	 */
	public static OccasionSpec defaults() {
		return new OccasionSpec(null, null, false, null, null, null);
	}

}

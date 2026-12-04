package com.homework.util;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.function.Function;

/**
 * Deserializes ISO-8601 date-times into {@link Instant}.
 *
 * <p>
 * Accepted forms (the frontend always sends one of the first two via {@code localToIso}):
 * <ul>
 * <li>offset date-time, e.g. {@code 2026-07-19T16:00:00+04:00} (Zulu instants like
 * {@code 2026-07-19T12:00:00Z} fall in here too)</li>
 * <li>plain date-time without zone — interpreted as UTC by contract</li>
 * </ul>
 * Anything else fails fast with a {@link JsonParseException} instead of silently guessing
 * a local timezone.
 */
public class InstantDeserializer extends JsonDeserializer<Instant> {

	/** Accepted forms, tried in order; each maps the raw value to an {@link Instant}. */
	private static final List<Function<String, Instant>> PARSERS = List.of(
			value -> ZonedDateTime.parse(value).toInstant(),
			value -> LocalDateTime.parse(value).toInstant(ZoneOffset.UTC));

	@Override
	public Instant deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
		String value = p.getText().trim();

		DateTimeParseException lastFailure = null;
		for (Function<String, Instant> parser : PARSERS) {
			try {
				return parser.apply(value);
			}
			catch (DateTimeParseException e) {
				lastFailure = e;
			}
		}
		throw new JsonParseException(p, "Unable to parse Instant from value: " + value, lastFailure);
	}

}

package com.homework.util;

import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for the lenient {@link InstantDeserializer} contract: offset date-times and
 * Zulu instants parse as-is, plain (zone-less) date-times are interpreted as UTC, and
 * anything else fails fast.
 */
class InstantDeserializerTest {

	private static final InstantDeserializer DESERIALIZER = new InstantDeserializer();

	private static Instant parse(String json) throws IOException {
		try (JsonParser parser = new ObjectMapper().getFactory().createParser(json)) {
			parser.nextToken();
			return DESERIALIZER.deserialize(parser, null);
		}
	}

	@Test
	void parsesOffsetDateTime() throws IOException {
		assertEquals(Instant.parse("2026-07-19T12:00:00Z"), parse("\"2026-07-19T16:00:00+04:00\""));
	}

	@Test
	void parsesZuluInstant() throws IOException {
		assertEquals(Instant.parse("2026-07-19T12:00:00Z"), parse("\"2026-07-19T12:00:00Z\""));
	}

	@Test
	void treatsZonelessDateTimeAsUtc() throws IOException {
		Instant expected = LocalDateTime.of(2026, 7, 19, 12, 0).toInstant(ZoneOffset.UTC);
		assertEquals(expected, parse("\"2026-07-19T12:00:00\""));
	}

	@Test
	void rejectsUnrecognizedFormats() {
		assertThrows(JsonParseException.class, () -> parse("\"19/07/2026 12:00\""));
		assertThrows(JsonParseException.class, () -> parse("\"not a date\""));
	}

}

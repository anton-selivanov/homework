package com.homework.productkinds;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.util.Json;

/**
 * The record ⇄ JSONB mapping for kind specs (step 0.2): one consistent serialize /
 * deserialize pair used wherever a spec record is written to or read from a {@code specs}
 * JSONB column.
 */
public final class Specs {

	private Specs() {
	}

	/**
	 * Serializes a spec record to its JSONB document.
	 * @throws IllegalStateException if Jackson cannot serialize it — a programming error
	 */
	public static String write(ObjectMapper mapper, Object spec) {
		return Json.serialize(mapper, spec);
	}

	/**
	 * Reads a {@code specs} JSONB document back into its spec record type.
	 * @throws IllegalStateException on malformed JSON
	 */
	public static <T> T read(ObjectMapper mapper, Class<T> specType, String json) {
		try {
			return mapper.readValue(json, specType);
		}
		catch (JsonProcessingException e) {
			throw new IllegalStateException("Stored specs JSON is not valid for " + specType.getSimpleName(), e);
		}
	}

}

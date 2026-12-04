package com.homework.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Shared helpers for the JSON blobs stored in the model's JSONB columns.
 *
 * <p>
 * Two families live here:
 * <ul>
 * <li><em>strict</em> — {@link #serialize} / {@link #tree}: the write path and callers
 * that treat malformed JSON as a bug surface it as an {@link IllegalStateException}
 * (5xx).</li>
 * <li><em>tolerant</em> — {@link #object} / {@link #textList} / {@link #longList} /
 * {@link #uuidList} / {@link #contains} / {@link #kindJson}: the read path (D22, "the
 * type-safety net is the write path"). A missing or malformed section degrades to
 * {@code null} / empty instead of taking the whole list down with it. The copy-pasted
 * try/catch the DTOs and product readers each kept a private copy of lives here
 * once.</li>
 * </ul>
 */
public final class Json {

	private Json() {
	}

	/**
	 * Serializes {@code value} to a JSON string.
	 * @throws IllegalStateException if Jackson cannot serialize it — a programming error
	 * surfaced as a 5xx rather than a raw stack trace
	 */
	public static String serialize(ObjectMapper mapper, Object value) {
		try {
			return mapper.writeValueAsString(value);
		}
		catch (JsonProcessingException e) {
			throw new IllegalStateException("Failed to serialize to JSON", e);
		}
	}

	/**
	 * Reads a stored JSON document (e.g. a settings blob) as a tree.
	 * @throws IllegalStateException on malformed JSON.
	 */
	public static JsonNode tree(ObjectMapper mapper, String json) {
		try {
			return mapper.readTree(json);
		}
		catch (JsonProcessingException e) {
			throw new IllegalStateException("Stored JSON is not valid", e);
		}
	}

	// ------------------------------------------------------------------
	// Tolerant reads (D22) — a missing / malformed section degrades to null
	// ------------------------------------------------------------------

	/**
	 * A stored JSON document as a tree: blank, malformed, or a JSON {@code null} node all
	 * degrade to {@code null} (the read path must not fail on a stray row).
	 */
	public static JsonNode object(ObjectMapper mapper, String json) {
		if (json == null || json.isBlank()) {
			return null;
		}
		try {
			JsonNode node = mapper.readTree(json);
			return (node == null || node.isNull()) ? null : node;
		}
		catch (JsonProcessingException e) {
			return null;
		}
	}

	/**
	 * A JSON array of text elements as a {@code List}; {@code null} when absent / not an
	 * array.
	 */
	public static List<String> textList(ObjectMapper mapper, String json) {
		JsonNode node = object(mapper, json);
		if (node == null || !node.isArray()) {
			return null;
		}
		List<String> out = new ArrayList<>(node.size());
		for (JsonNode el : node) {
			if (!el.isNull()) {
				out.add(el.asText());
			}
		}
		return out;
	}

	/**
	 * A JSON array of numbers as a {@code List}; {@code null} when absent / not an array.
	 */
	public static List<Long> longList(ObjectMapper mapper, String json) {
		JsonNode node = object(mapper, json);
		if (node == null || !node.isArray()) {
			return null;
		}
		List<Long> out = new ArrayList<>(node.size());
		for (JsonNode el : node) {
			if (el.isNumber()) {
				out.add(el.asLong());
			}
		}
		return out;
	}

	/**
	 * A JSON array of UUIDs as a {@code List}; {@code null} when absent / not an array. A
	 * non-parsable element is skipped (a data anomaly must not fail the read).
	 */
	public static List<UUID> uuidList(ObjectMapper mapper, String json) {
		JsonNode node = object(mapper, json);
		if (node == null || !node.isArray()) {
			return null;
		}
		List<UUID> out = new ArrayList<>(node.size());
		for (JsonNode el : node) {
			try {
				out.add(UUID.fromString(el.asText()));
			}
			catch (IllegalArgumentException ignored) {
				// a non-uuid element is a data anomaly — skip it rather than failing the
				// read
			}
		}
		return out;
	}

	/**
	 * Whether a JSON array of text ids contains {@code value} (the in-Java twin of a
	 * containment query).
	 */
	public static boolean contains(ObjectMapper mapper, String jsonArray, String value) {
		JsonNode array = object(mapper, jsonArray);
		if (array == null || !array.isArray()) {
			return false;
		}
		for (JsonNode element : array) {
			if (value.equals(element.asText())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * {@code ["<kind>"]} — the single-element JSON document the kind containment query
	 * takes.
	 */
	public static String kindJson(ObjectMapper mapper, String kind) {
		return serialize(mapper, List.of(kind));
	}

}

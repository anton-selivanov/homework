package com.homework.service.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Product;
import com.homework.util.Json;
import com.homework.productkinds.Specs;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The shared tolerant JSON/UUID/spec read helpers the {@code product}-table readers
 * ({@link PostSource}/{@link OccasionSource}/{@link SubjectSource}/{@link QuizSource}/
 * {@link TaskSource}) use to restore the wire-shaped carriers from a row's
 * {@code kinds}/{@code subjects}/{@code authors}/{@code specs}/{@code references} JSONB
 * sections. Tolerant by design (D22): a missing or malformed section degrades to the
 * null/empty value instead of failing the whole read — the type-safety net is the write
 * path and the test seed.
 */
@Component
public class ProductReads {

	private final ObjectMapper objectMapper;

	public ProductReads(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	/** {@code ["<kind>"]} — the JSON document the kind containment query takes. */
	public String kindJson(String kind) {
		return Json.kindJson(objectMapper, kind);
	}

	/**
	 * {@code [product id]} — the subject's product id as a {@code subjects} list element.
	 */
	public String subjectProductJson(UUID product) {
		return Json.serialize(objectMapper, List.of(product));
	}

	/** The ids of the given product rows. */
	public Set<UUID> productIds(List<Product> products) {
		Set<UUID> out = new LinkedHashSet<>();
		for (Product p : products) {
			out.add(p.getId());
		}
		return out;
	}

	/** The product's first subject's product id (a row files at most one). */
	public Optional<UUID> subjectProductOf(Product p) {
		JsonNode subjects = readTree(p.getSubjects());
		if (subjects.isArray() && subjects.size() > 0) {
			UUID id = uuidOf(subjects.get(0));
			return id == null ? Optional.empty() : Optional.of(id);
		}
		return Optional.empty();
	}

	/**
	 * The first element of a JSON list of ids (the product's {@code authors}) as a
	 * {@code Long}; {@code null} for an empty/absent/malformed list.
	 */
	public Long firstLong(String json) {
		JsonNode list = readTree(json);
		if (list.isArray() && list.size() > 0 && list.get(0).isNumber()) {
			return list.get(0).asLong();
		}
		return null;
	}

	/** A JSON element as a UUID ({@code null} when it is not a parsable UUID). */
	public UUID uuidOf(JsonNode node) {
		if (node == null || !node.isTextual()) {
			return null;
		}
		try {
			return UUID.fromString(node.asText());
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

	/**
	 * Whether a JSON array of kind ids contains the given kind (the in-Java twin of the
	 * repository's {@code kinds @> …} containment, for the by-id paths).
	 */
	public boolean containsText(String jsonArray, String value) {
		return Json.contains(objectMapper, jsonArray, value);
	}

	/**
	 * A {@code specs} JSONB document as its spec record — a malformed document degrades
	 * to the spec's defaults instead of failing the whole list (tolerant read, D22).
	 */
	public <T> T readSpecs(Class<T> specType, String json, T fallback) {
		if (json == null || json.isBlank()) {
			return fallback;
		}
		try {
			return Specs.read(objectMapper, specType, json);
		}
		catch (RuntimeException e) {
			return fallback;
		}
	}

	/** A stored JSON document as a tree ({@code null}/blank → the missing node). */
	public JsonNode readTree(String json) {
		if (json == null || json.isBlank()) {
			return objectMapper.nullNode();
		}
		try {
			return Json.tree(objectMapper, json);
		}
		catch (RuntimeException e) {
			return objectMapper.nullNode();
		}
	}

	/**
	 * An integral specs field ({@code order}/{@code weight}), or {@code null} when absent
	 * / not an integer.
	 */
	public Integer intOrNull(JsonNode node, String field) {
		JsonNode value = node.path(field);
		return value.isIntegralNumber() ? value.asInt() : null;
	}

	/**
	 * An enum constant by name, degrading to the default when the stored value is
	 * unknown.
	 */
	public <E extends Enum<E>> E enumOrDefault(String name, E fallback, Class<E> type) {
		if (name == null || name.isBlank()) {
			return fallback;
		}
		try {
			return Enum.valueOf(type, name);
		}
		catch (IllegalArgumentException e) {
			return fallback;
		}
	}

	/** {@code ?, ?, …} — one IN-clause placeholder per element. */
	public static String inClause(int n) {
		return String.join(",", Collections.nCopies(n, "?"));
	}

}

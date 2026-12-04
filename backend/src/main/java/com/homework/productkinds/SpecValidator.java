package com.homework.productkinds;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Validates a row's {@code specs} JSONB document against the kind's declared spec type —
 * the "test-seed net" (see {@code docs/DATA_MODEL.md} §5.3).
 *
 * <p>
 * <strong>Own keys only:</strong> a kind's declared fields are checked for requiredness
 * ({@link SpecRequired}) and for the seeded value round-tripping through the declared
 * type (the drift guard). <strong>Unknown keys are tolerated</strong> — they pass through
 * untouched; free-form pockets are simply tolerated keys (D23), which supersedes the
 * strict "undeclared field is a bug" reading of principle 3.
 *
 * <p>
 * Lives in main code on purpose: step 2.5 (re-point writes) will reuse it as the
 * backend's full kind validation (D22).
 */
public final class SpecValidator {

	private SpecValidator() {
	}

	/**
	 * Validates {@code specsJson} against the kind's declared spec contract.
	 * @param mapper the app ObjectMapper (ISO-8601 instants, lenient
	 * {@code InstantDeserializer})
	 * @param kind the kind whose spec type governs the document
	 * @param specsJson the {@code specs} document to validate ({@code null}/null-node =
	 * empty)
	 * @return the violations — empty when the specs are valid
	 */
	public static <T> List<String> validate(ObjectMapper mapper, Kind<T> kind, JsonNode specsJson) {
		String kindId = kind.id();
		Class<?> specType = kind.specs().getClass();
		if (specsJson == null || specsJson.isNull()) {
			specsJson = mapper.createObjectNode();
		}
		if (!specsJson.isObject()) {
			return List.of(kindId + ": specs must be a JSON object");
		}

		List<String> violations = new ArrayList<>();

		// 1. required own keys must be present (per-kind requiredness, D17)
		for (RecordComponent component : specType.getRecordComponents()) {
			JsonNode seeded = specsJson.get(component.getName());
			if (component.isAnnotationPresent(SpecRequired.class) && (seeded == null || seeded.isNull())) {
				violations.add(kindId + ": required specs field '" + component.getName() + "' is missing");
			}
		}

		// 2. own keys must read into the declared type (unknown keys tolerated)
		Object spec;
		try {
			ObjectMapper tolerant = mapper.copy().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
			spec = tolerant.treeToValue(specsJson, specType);
		}
		catch (JsonProcessingException e) {
			violations.add(kindId + ": specs do not match the declared type: " + e.getMessage());
			return violations;
		}

		// 3. drift guard: every seeded own key must survive the declared type unchanged
		for (RecordComponent component : specType.getRecordComponents()) {
			JsonNode seeded = specsJson.get(component.getName());
			if (seeded == null || seeded.isNull()) {
				continue; // absent own keys fall back to the record's defaults
			}
			Object accessorValue;
			try {
				accessorValue = component.getAccessor().invoke(spec);
			}
			catch (ReflectiveOperationException e) {
				throw new IllegalStateException("Cannot read component " + component.getName(), e);
			}
			Object seededValue = mapper.convertValue(seeded,
					mapper.getTypeFactory().constructType(component.getGenericType()));
			if (!Objects.equals(accessorValue, seededValue)) {
				violations.add(kindId + ": specs field '" + component.getName()
						+ "' does not round-trip through the declared type: seeded " + seeded + " -> " + accessorValue);
			}
		}

		return List.copyOf(violations);
	}

	/**
	 * Validates and throws when invalid — the form a write-path will call (step 2.5) and
	 * the red-case assertion helper for the test-seed net.
	 * @throws IllegalStateException carrying every violation, one per line
	 */
	public static <T> void requireValid(ObjectMapper mapper, Kind<T> kind, JsonNode specsJson) {
		List<String> violations = validate(mapper, kind, specsJson);
		if (!violations.isEmpty()) {
			throw new IllegalStateException(String.join("\n", violations));
		}
	}

}

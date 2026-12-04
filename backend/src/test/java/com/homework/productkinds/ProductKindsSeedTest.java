package com.homework.productkinds;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.homework.util.InstantDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Step 0.3 done-criterion: the test-seed net. One seed row per registered kind
 * ({@code src/main/resources/seed/test/all-kinds.json} — the {@code seed/test} purpose
 * folder of step 5.1), each validated through its kind type — required own keys present,
 * declared types hold, unknown keys tolerated — and the seed covers the registry exactly
 * (the drift net).
 */
class ProductKindsSeedTest {

	/**
	 * An app-equivalent mapper: the Spring builder config applies ISO-8601 (JavaTime
	 * module) + the lenient {@link InstantDeserializer} — see {@code JacksonConfig} (same
	 * construction as {@link ProductTypeRegistryRoundTripTest}).
	 */
	private final ObjectMapper mapper = newMapper();

	private static ObjectMapper newMapper() {
		ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
		mapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		SimpleModule module = new SimpleModule("InstantModule");
		module.addDeserializer(Instant.class, new InstantDeserializer());
		mapper.registerModule(module);
		return mapper;
	}

	@BeforeEach
	void bootKinds() {
		ProductTypeRegistry.clearForTests();
		ProductTypeRegistry.boot();
	}

	private List<JsonNode> seedRows() throws IOException {
		try (InputStream in = getClass().getResourceAsStream("/seed/test/all-kinds.json")) {
			assertTrue(in != null, "test seed resource /seed/test/all-kinds.json is missing");
			JsonNode root = mapper.readTree(in);
			assertTrue(root.isArray(), "test seed must be an array of rows");
			List<JsonNode> rows = new ArrayList<>();
			root.forEach(rows::add);
			return rows;
		}
	}

	private JsonNode rowFor(String kindId) throws IOException {
		for (JsonNode row : seedRows()) {
			JsonNode kinds = row.get("kinds");
			if (kinds != null) {
				for (JsonNode kind : kinds) {
					if (kindId.equals(kind.asText())) {
						return row;
					}
				}
			}
		}
		throw new AssertionError("seed row for kind '" + kindId + "' not found");
	}

	@Test
	void seedHasExactlyOneRowPerRegisteredKind() throws IOException {
		Set<String> seeded = new HashSet<>();
		for (JsonNode row : seedRows()) {
			JsonNode kinds = row.get("kinds");
			assertTrue(kinds != null && kinds.isArray() && kinds.size() >= 1,
					"each seed row needs a non-empty kinds list");
			for (JsonNode kind : kinds) {
				assertTrue(seeded.add(kind.asText()), "kind '" + kind.asText() + "' appears in more than one seed row");
			}
		}

		Set<String> registered = new HashSet<>();
		for (Kind<?> kind : ProductTypeRegistry.all()) {
			registered.add(kind.id());
		}

		// Adding a kind without a seed row — or a stale row — turns this red.
		assertEquals(registered, seeded, "the test seed must cover exactly the registered kinds");
	}

	@Test
	void everyRowSpecsValidateAgainstItsKindType() throws IOException {
		for (JsonNode row : seedRows()) {
			Kind<?> kind = ProductTypeRegistry.byId(row.get("kinds").get(0).asText());
			List<String> violations = SpecValidator.validate(mapper, kind, row.get("specs"));
			assertTrue(violations.isEmpty(), "seed row '" + row.get("name") + "' must validate: " + violations);
		}
	}

	@Test
	void unknownKeysAreTolerated() throws IOException {
		// The green seed deliberately carries unknown keys (pockets + junk) —
		// tolerance is designed behavior, not an accident.
		JsonNode postSpecs = rowFor("post").get("specs");
		assertTrue(postSpecs.has("pocket"), "the post seed row must demonstrate a free-form pocket");
		assertTrue(postSpecs.has("sourceNote"), "the post seed row must demonstrate a tolerated unknown key");

		JsonNode questionSpecs = rowFor("question").get("specs");
		assertTrue(questionSpecs.has("pocket"), "the question seed row must demonstrate a free-form pocket");

		assertTrue(SpecValidator.validate(mapper, ProductTypeRegistry.byId("post"), postSpecs).isEmpty());
		assertTrue(SpecValidator.validate(mapper, ProductTypeRegistry.byId("question"), questionSpecs).isEmpty());
	}

	@Test
	void missingRequiredOwnKeyFails() throws IOException {
		ObjectNode specs = (ObjectNode) rowFor("occasion").get("specs").deepCopy();
		specs.remove("start");

		IllegalStateException e = assertThrows(IllegalStateException.class,
				() -> SpecValidator.requireValid(mapper, ProductTypeRegistry.byId("occasion"), specs));
		assertTrue(e.getMessage().contains("start"),
				"violation must name the missing required field: " + e.getMessage());
	}

	@Test
	void malformedOwnKeyFails() throws IOException {
		ObjectNode specs = (ObjectNode) rowFor("post").get("specs").deepCopy();
		specs.put("tags", "not-a-list");

		IllegalStateException e = assertThrows(IllegalStateException.class,
				() -> SpecValidator.requireValid(mapper, ProductTypeRegistry.byId("post"), specs));
		assertTrue(e.getMessage().contains("tags"), "violation must name the malformed field: " + e.getMessage());
	}

}

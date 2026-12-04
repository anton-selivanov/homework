package com.homework.dto.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Product;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ProductResponse#from(Product, ObjectMapper)} maps a stored row to its response:
 * the JSONB sections parse into the client's shapes, and missing or malformed sections
 * degrade to null instead of throwing (D22 — the type-safety net lives on the write path,
 * not on reads).
 */
class ProductResponseTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private static final UUID SUBJECT_ID = UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479");

	private static Product row() {
		Product p = new Product();
		p.setKinds("[\"post\", \"lesson\"]");
		p.setName("A title");
		p.setBody("the body");
		p.setAuthors("[1, 2]");
		p.setSubjects("[\"" + SUBJECT_ID + "\"]");
		p.setReferences("{\"media\":[7], \"members\":[{\"id\":\"" + SUBJECT_ID + "\", \"order\":1}]}");
		p.setSpecs("{\"color\":\"#ff0000\"}");
		p.setCreated(Instant.parse("2026-01-01T00:00:00Z"));
		p.setUpdated(Instant.parse("2026-01-02T00:00:00Z"));
		return p;
	}

	@Test
	void mapsEverySectionIntoItsClientShape() {
		ProductResponse r = ProductResponse.from(row(), MAPPER);

		assertEquals(List.of("post", "lesson"), r.kinds(), "kinds should parse into a list of ids");
		assertEquals("A title", r.name());
		assertEquals("the body", r.body());
		assertEquals(List.of(1L, 2L), r.authors(), "authors should parse into person-id longs");
		assertEquals(List.of(SUBJECT_ID), r.subjects(), "subjects should parse into product-id uuids");

		JsonNode refs = r.references();
		assertNotNull(refs, "references should be a raw JSON object");
		assertEquals(7, refs.get("media").get(0).asInt());
		assertEquals(1, refs.get("members").get(0).get("order").asInt());

		JsonNode specs = r.specs();
		assertNotNull(specs, "specs should be a raw JSON object");
		assertEquals("#ff0000", specs.get("color").asText());

		assertEquals(Instant.parse("2026-01-01T00:00:00Z"), r.created());
		assertEquals(Instant.parse("2026-01-02T00:00:00Z"), r.updated());
	}

	@Test
	void missingOrMalformedSectionsMapToNullInsteadOfFailing() {
		Product p = row();
		p.setKinds(null);
		p.setAuthors("");
		p.setSubjects("{not a list");
		p.setReferences("garbage[[");
		p.setSpecs(null);

		ProductResponse r = ProductResponse.from(p, MAPPER);

		assertNull(r.kinds(), "a null kinds column should map to null");
		assertNull(r.authors(), "a blank authors column should map to null");
		assertNull(r.subjects(), "a malformed subjects column should map to null, not throw");
		assertNull(r.references(), "a malformed references column should map to null, not throw");
		assertNull(r.specs(), "a null specs column should map to null");
		assertEquals("A title", r.name(), "the plain columns are unaffected by malformed JSONB");
	}

	@Test
	void skipsAnomalousElementsInsteadOfFailingTheList() {
		Product p = row();
		p.setAuthors("[1, \"x\", null, 2]");
		p.setSubjects("[\"" + SUBJECT_ID + "\", \"not-a-uuid\"]");

		ProductResponse r = ProductResponse.from(p, MAPPER);

		assertEquals(List.of(1L, 2L), r.authors(), "non-number author ids should be skipped");
		assertTrue(r.subjects().contains(SUBJECT_ID), "the valid uuid subject should be kept");
		assertEquals(1, r.subjects().size(), "the non-uuid subject should be skipped");
	}

}

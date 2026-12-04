package com.homework.service.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.homework.util.InstantDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The product-row upserts (refactor plan step 2.4): each {@code upsert*Row} writes a
 * product row (kinds, name, body, authors/subjects, the product-kinds registry
 * {@code specs}) with the row's own UUID as the stable id — the subject's specs carry the
 * legacy color/order/parent, and a question's {@code options} stay raw JSON (the
 * polymorphic scored/pair shape, stored verbatim).
 */
class ProductStoreTest {

	private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");

	private static final Instant UPDATED = Instant.parse("2026-01-02T00:00:00Z");

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	/**
	 * An app-equivalent mapper (JavaTime + the lenient {@link InstantDeserializer}), the
	 * way the spec records serialize {@code Instant}s to ISO-8601 — see
	 * {@code JacksonConfig}.
	 */
	private final ObjectMapper mapper = newMapper();

	private final ProductStore mirror = new ProductStore(jdbcTemplate, mapper);

	private final UUID subject1 = UUID.randomUUID();

	private final UUID subject3 = UUID.randomUUID();

	private final UUID questionId = UUID.randomUUID();

	private final UUID quizId = UUID.randomUUID();

	private final UUID task55 = UUID.randomUUID();

	private final UUID task56 = UUID.randomUUID();

	private final UUID errand42 = UUID.randomUUID();

	private static ObjectMapper newMapper() {
		ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
		mapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		SimpleModule module = new SimpleModule("InstantModule");
		module.addDeserializer(Instant.class, new InstantDeserializer());
		mapper.registerModule(module);
		return mapper;
	}

	@Test
	void upsertSubjectRowWritesTheProductAndItsSpecs() {
		// 6.1 slice 16: the shared write-path upsert (the seed, the write path and the
		// subject drop migrator all persist through it) - the row's own UUID is the
		// stable product id, and the specs carry the legacy color/order/parent.
		mirror.upsertSubjectRow(new ProductStore.SubjectUpsert(subject1, "History", "Past events", 2, "#e8a33d", true));

		verify(jdbcTemplate).update(
				contains("ON CONFLICT (id)"), eq(subject1), eq("[\"subject\"]"), eq("History"), eq("Past events"),
				eq("[]"), eq("[]"), isNull(), argThat((String s) -> s.contains("\"color\":\"#e8a33d\"")
						&& s.contains("\"order\":2") && s.contains("\"parent\":true")),
				any(Timestamp.class), any(Timestamp.class));
	}

	@Test
	void matchQuestionOptionsStayRawJson() {
		// The raw-JSON choice (6.1 slice 15) now lives in the shared write-path upsert
		// (the seed, the write path and the quiz drop migrator all persist questions
		// through it, so the shape cannot drift) - the row's own UUID is the stable
		// product id, and the MATCH/SORT pair shape is stored verbatim, not typed.
		mirror.upsertQuestionRow(new ProductStore.QuestionUpsert(questionId, quizId, "Pair them", "MATCH",
				"[{\"left\":\"a\",\"right\":\"b\"}]", "ALL_OR_NOTHING"));

		// The legacy options array is stored verbatim - the typed round-trip would have
		// corrupted the pairs (see the ProductStore class note).
		verify(jdbcTemplate).update(contains("ON CONFLICT (id)"), eq(questionId), eq("[\"question\"]"), isNull(),
				eq("Pair them"), eq("[]"), eq("[]"), isNull(),
				argThat((String s) -> s.contains("\"type\":\"MATCH\"")
						&& s.contains("\"options\":[{\"left\":\"a\",\"right\":\"b\"}]")
						&& s.contains("\"scorer\":\"ALL_OR_NOTHING\"")),
				any(Timestamp.class), any(Timestamp.class));
	}

	@Test
	void upsertTaskRowWritesTheProductWithItsErrandLinkAndSpecs() {
		// 6.1 errand-decommission slice: the shared write-path upsert - the row's own
		// UUID is the stable product id, the text is the name, the weight + order the
		// specs (an absent weight stays out of the JSON), the author/subject the owning
		// errand's own, and the errand (errand id IS the post base) the references
		// link. The done/proof state is deliberately not mirrored - it stays on the
		// assignment's records (P6).
		mirror.upsertTaskRow(new ProductStore.TaskUpsert(task55, errand42, 1, "Water the plants", 2, 7L, subject3));

		verify(jdbcTemplate).update(contains("ON CONFLICT (id)"), eq(task55), eq("[\"task\"]"), eq("Water the plants"),
				isNull(), eq("[7]"), eq("[\"" + subject3 + "\"]"), eq("[\"" + errand42 + "\"]"),
				argThat((String s) -> s.contains("\"weight\":2") && s.contains("\"order\":1")), any(Timestamp.class),
				any(Timestamp.class));

		// an absent weight stays out of the specs JSON
		mirror.upsertTaskRow(new ProductStore.TaskUpsert(task56, errand42, 2, "Fertilize", null, 7L, subject3));
		verify(jdbcTemplate).update(contains("ON CONFLICT (id)"), eq(task56), eq("[\"task\"]"), eq("Fertilize"),
				isNull(), eq("[7]"), eq("[\"" + subject3 + "\"]"), eq("[\"" + errand42 + "\"]"),
				argThat((String s) -> !s.contains("weight") && s.contains("\"order\":2")), any(Timestamp.class),
				any(Timestamp.class));
	}

}

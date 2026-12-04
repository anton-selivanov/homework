package com.homework.productkinds;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.util.InstantDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Step 0.2 done-criterion: a Jackson round-trip test per kind ({@code post},
 * {@code occasion}, {@code question}, {@code subject}, {@code quiz} — the latter two
 * added with the step 2.3 backfill) plus registry-driven resolution and an idempotent
 * {@link ProductTypeRegistry#boot()}.
 */
class ProductTypeRegistryRoundTripTest {

	/**
	 * An app-equivalent mapper: the Spring builder config applies ISO-8601 (JavaTime
	 * module) + the lenient {@link InstantDeserializer} — see {@code JacksonConfig}.
	 */
	private ObjectMapper mapper() {
		ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
		mapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		SimpleModule module = new SimpleModule("InstantModule");
		module.addDeserializer(Instant.class, new InstantDeserializer());
		mapper.registerModule(module);
		return mapper;
	}

	@BeforeEach
	void cleanRegistry() {
		ProductTypeRegistry.clearForTests();
	}

	@Test
	void postSpecRoundTrips() {
		ObjectMapper mapper = mapper();
		PostSpec spec = new PostSpec(List.of("history", "term-2"), List.of("42", "7"));

		PostSpec back = Specs.read(mapper, PostSpec.class, Specs.write(mapper, spec));

		assertEquals(spec, back);
	}

	@Test
	void postSpecDefaultsRoundTripAsEmptyLists() {
		ObjectMapper mapper = mapper();
		String json = Specs.write(mapper, PostSpec.defaults());

		assertEquals("{\"tags\":[],\"related\":[]}", json);
		assertEquals(PostSpec.defaults(), Specs.read(mapper, PostSpec.class, json));
	}

	@Test
	void occasionSpecRoundTripsInstantsAsIso8601() {
		ObjectMapper mapper = mapper();
		Instant start = Instant.parse("2026-11-16T09:00:00Z");
		Instant end = Instant.parse("2026-11-16T10:30:00Z");
		OccasionSpec spec = new OccasionSpec(start, end, false, "#4a90d9", "Library", null);

		String json = Specs.write(mapper, spec);
		OccasionSpec back = Specs.read(mapper, OccasionSpec.class, json);

		assertEquals(spec, back);
		assertTrue(json.contains("2026-11-16T09:00:00Z"), "start must be an ISO-8601 string, was: " + json);
	}

	@Test
	void occasionSpecToleratesZoneLessDateTimesOnRead() {
		ObjectMapper mapper = mapper();
		String json = "{\"start\":\"2026-11-16T09:00:00\",\"end\":\"2026-11-16T10:30:00\",\"allDay\":true}";

		OccasionSpec back = Specs.read(mapper, OccasionSpec.class, json);

		assertEquals(Instant.parse("2026-11-16T09:00:00Z"), back.start());
		assertEquals(Instant.parse("2026-11-16T10:30:00Z"), back.end());
		assertEquals(true, back.allDay());
	}

	@Test
	void questionSpecRoundTripsWithCurrentDbShape() {
		ObjectMapper mapper = mapper();
		QuestionSpec spec = new QuestionSpec(QuizQuestionType.CHOICE,
				List.of(new QuestionSpec.QuestionItem("Paris", 1.0), new QuestionSpec.QuestionItem("Lyon", 0.0)),
				ScorerStrategy.BEST_PICK, 2.0);

		QuestionSpec back = Specs.read(mapper, QuestionSpec.class, Specs.write(mapper, spec));

		assertEquals(spec, back);
	}

	@Test
	void questionSpecOmitsAbsentWeight() {
		ObjectMapper mapper = mapper();
		QuestionSpec spec = new QuestionSpec(QuizQuestionType.TEXT,
				List.of(new QuestionSpec.QuestionItem("photosynthesis", 1.0)), ScorerStrategy.PARTIAL_CREDIT, null);

		String json = Specs.write(mapper, spec);

		assertEquals(spec, Specs.read(mapper, QuestionSpec.class, json));
		assertTrue(!json.contains("weight"), "absent weight must not be serialized, was: " + json);
	}

	@Test
	void subjectSpecRoundTrips() {
		ObjectMapper mapper = mapper();
		SubjectSpec spec = new SubjectSpec("#e8a33d", 3, true);

		SubjectSpec back = Specs.read(mapper, SubjectSpec.class, Specs.write(mapper, spec));

		assertEquals(spec, back);
	}

	@Test
	void subjectSpecOmitsAbsentColorAndOrder() {
		ObjectMapper mapper = mapper();
		String json = Specs.write(mapper, SubjectSpec.defaults());

		assertEquals(SubjectSpec.defaults(), Specs.read(mapper, SubjectSpec.class, json));
		assertTrue(!json.contains("color") && !json.contains("order"),
				"absent color/order must not be serialized, was: " + json);
	}

	@Test
	void quizSpecRoundTripsAsTheEmptyDocument() {
		ObjectMapper mapper = mapper();
		String json = Specs.write(mapper, QuizSpec.defaults());

		assertEquals("{}", json);
		assertEquals(QuizSpec.defaults(), Specs.read(mapper, QuizSpec.class, json));
	}

	@Test
	void bootRegistersAllEightKindsIdempotently() {
		ProductTypeRegistry.boot();
		ProductTypeRegistry.boot();

		assertTrue(ProductTypeRegistry.isRegistered("post"));
		assertTrue(ProductTypeRegistry.isRegistered("occasion"));
		assertTrue(ProductTypeRegistry.isRegistered("question"));
		assertTrue(ProductTypeRegistry.isRegistered("subject"));
		assertTrue(ProductTypeRegistry.isRegistered("quiz"));
		assertTrue(ProductTypeRegistry.isRegistered("answer"));
		assertTrue(ProductTypeRegistry.isRegistered("proof"));
		assertTrue(ProductTypeRegistry.isRegistered("task"));
		assertEquals(8, ProductTypeRegistry.all().size());
	}

	@Test
	void registryDrivenRoundTripPerKind() {
		ObjectMapper mapper = mapper();
		ProductTypeRegistry.boot();

		Kind<PostSpec> post = ProductTypeRegistry.byId("post");
		assertEquals(PostSpec.defaults(), Specs.read(mapper, PostSpec.class, Specs.write(mapper, post.specs())));

		Kind<OccasionSpec> occasion = ProductTypeRegistry.byId("occasion");
		assertEquals(OccasionSpec.defaults(),
				Specs.read(mapper, OccasionSpec.class, Specs.write(mapper, occasion.specs())));

		Kind<QuestionSpec> question = ProductTypeRegistry.byId("question");
		QuestionSpec spec = question.specs();
		assertSame(QuizQuestionType.CHOICE, spec.type());
		QuestionSpec back = Specs.read(mapper, QuestionSpec.class, Specs.write(mapper, spec));
		assertEquals(spec, back);

		Kind<SubjectSpec> subject = ProductTypeRegistry.byId("subject");
		assertEquals(SubjectSpec.defaults(),
				Specs.read(mapper, SubjectSpec.class, Specs.write(mapper, subject.specs())));

		Kind<QuizSpec> quiz = ProductTypeRegistry.byId("quiz");
		assertEquals(QuizSpec.defaults(), Specs.read(mapper, QuizSpec.class, Specs.write(mapper, quiz.specs())));

		Kind<AnswerSpec> answer = ProductTypeRegistry.byId("answer");
		assertEquals(AnswerSpec.defaults(), Specs.read(mapper, AnswerSpec.class, Specs.write(mapper, answer.specs())));

		Kind<TaskSpec> task = ProductTypeRegistry.byId("task");
		assertEquals(TaskSpec.defaults(), Specs.read(mapper, TaskSpec.class, Specs.write(mapper, task.specs())));
	}

	@Test
	void answerSpecRoundTripsAndOmitsAnAbsentValue() {
		ObjectMapper mapper = mapper();
		AnswerSpec spec = new AnswerSpec("Paris");

		assertEquals(spec, Specs.read(mapper, AnswerSpec.class, Specs.write(mapper, spec)));

		String empty = Specs.write(mapper, AnswerSpec.defaults());
		assertEquals("{}", empty, "an absent value must not be serialized, was: " + empty);
		assertEquals(AnswerSpec.defaults(), Specs.read(mapper, AnswerSpec.class, empty));
	}

	@Test
	void taskSpecRoundTripsAndOmitsAbsentFields() {
		ObjectMapper mapper = mapper();
		TaskSpec spec = new TaskSpec(3, 2);

		assertEquals(spec, Specs.read(mapper, TaskSpec.class, Specs.write(mapper, spec)));

		String empty = Specs.write(mapper, TaskSpec.defaults());
		assertEquals("{}", empty, "absent weight/order must not be serialized, was: " + empty);
		assertEquals(TaskSpec.defaults(), Specs.read(mapper, TaskSpec.class, empty));
	}

	@Test
	void sharedBuildingBlocksAreWiredPerKind() {
		ProductTypeRegistry.boot();

		for (Kind<?> kind : ProductTypeRegistry.all()) {
			// Workflow holds String[] pairs (no element-wise equals) — compare
			// behaviorally.
			assertEquals("draft", kind.workflow().initial());
			assertTrue(kind.workflow().canTransition("draft", "published"));
			assertFalse(kind.workflow().canTransition("retired", "draft"));
			assertEquals(Perms.editorWritesReaderResponds(), kind.perms());
		}

		// Members: the quiz is the one composed kind so far; the rest are atomic.
		for (String atomic : List.of("post", "occasion", "question", "subject", "answer", "task")) {
			assertEquals(MemberSpec.none(), ProductTypeRegistry.byId(atomic).members());
		}
		assertEquals(MemberSpec.required(List.of("question")), ProductTypeRegistry.byId("quiz").members());

		// Thing-edges per kind.
		assertEquals(Refs.mediaAndLinks(), ProductTypeRegistry.byId("post").references());
		assertEquals(Refs.mediaOnly(), ProductTypeRegistry.byId("occasion").references());
		assertEquals(Refs.mediaAndLinks(), ProductTypeRegistry.byId("question").references());
		assertEquals(Refs.linksOnly(), ProductTypeRegistry.byId("subject").references());
		assertEquals(Refs.linksOnly(), ProductTypeRegistry.byId("answer").references());
		assertEquals(Refs.noEdges(), ProductTypeRegistry.byId("quiz").references());
		assertEquals(Refs.linksOnly(), ProductTypeRegistry.byId("task").references());
	}

}

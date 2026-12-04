package com.homework.service.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.homework.carrier.OccasionRow;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.Post;
import com.homework.entity.Product;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.carrier.Subject;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The re-pointed read source (refactor plan step 2.4): product rows materialize back into
 * legacy-shaped entities with their legacy ids restored from the map, the plain-post
 * scoping (errand base rows excluded) and the question-member ordering are preserved, and
 * unknown ids surface the legacy 404 contract.
 */
class ProductSourceTest {

	private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");

	private static final UUID SUBJECT_PRODUCT = UUID.randomUUID();

	private static final UUID POST_PRODUCT = UUID.randomUUID();

	private static final UUID OCCASION_PRODUCT = UUID.randomUUID();

	private static final UUID QUIZ_PRODUCT = UUID.randomUUID();

	private static final UUID QUESTION_A = UUID.randomUUID();

	private static final UUID QUESTION_B = UUID.randomUUID();

	private static final UUID post10 = UUID.randomUUID();

	private static final UUID post12 = UUID.randomUUID();

	private static final UUID subject2 = UUID.randomUUID();

	private static final UUID subject99 = UUID.randomUUID();

	private static final UUID id9 = UUID.randomUUID();

	private static final UUID occasion11 = UUID.randomUUID();

	private static final UUID errand77 = UUID.randomUUID();

	private static final UUID task500 = UUID.randomUUID();

	private static final UUID task501 = UUID.randomUUID();

	private static final UUID quiz5 = UUID.randomUUID();

	private static final UUID question100 = UUID.randomUUID();

	private static final UUID question101 = UUID.randomUUID();

	private final ProductRepository productRepository = mock(ProductRepository.class);

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private ProductSource source;

	@BeforeEach
	void setUp() {
		ProductReads reads = new ProductReads(newMapper());
		source = new ProductSource(new PostSource(productRepository, reads, jdbcTemplate),
				new OccasionSource(productRepository, reads), new SubjectSource(productRepository, reads),
				new QuizSource(productRepository, reads), new TaskSource(productRepository, reads),
				new AnswerProofSource(productRepository, reads));
		when(jdbcTemplate.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), any()))
			.thenReturn(List.of());
	}

	private static ObjectMapper newMapper() {
		ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
		mapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		SimpleModule module = new SimpleModule("InstantModule");
		module.addDeserializer(Instant.class, new com.homework.util.InstantDeserializer());
		mapper.registerModule(module);
		return mapper;
	}

	private static Product product(UUID id, String kinds, String name, String body, String authors, String subjects,
			String references, String specs) {
		Product p = new Product();
		p.setId(id);
		p.setKinds(kinds);
		p.setName(name);
		p.setBody(body);
		p.setAuthors(authors);
		p.setSubjects(subjects);
		p.setReferences(references);
		p.setSpecs(specs);
		p.setCreated(CREATED);
		p.setUpdated(CREATED);
		return p;
	}

	@Test
	void plainPostsMaterializeLegacyEntitiesWithRestoredIds() {
		Product post = product(POST_PRODUCT, "[\"post\"]", "Title", "Body", "[7]", "[\"" + SUBJECT_PRODUCT + "\"]",
				null, "{\"tags\":[],\"related\":[]}");
		when(productRepository.findByKindContaining("[\"post\"]")).thenReturn(List.of(post));

		List<Post> posts = source.plainPosts();

		// the product UUID IS the id (no legacy map) - the row materializes as its own
		// product id, the subject its product id from the subjects section.
		assertEquals(1, posts.size());
		Post p = posts.get(0);
		assertEquals(POST_PRODUCT, p.getId());
		assertEquals("Title", p.getTitle());
		assertEquals("Body", p.getContent());
		assertEquals(7L, p.getAuthorId());
		assertEquals(SUBJECT_PRODUCT, p.getSubjectId());
		assertEquals(CREATED, p.getCreatedAt());
	}

	@Test
	void plainPostsExcludeErrandBaseRows() {
		Product plain = product(POST_PRODUCT, "[\"post\"]", "Plain", null, null, null, null, "{}");
		Product errandBase = product(UUID.randomUUID(), "[\"post\"]", "An errand base", null, null, null, null, "{}");
		UUID errandBaseProduct = errandBase.getId();
		when(productRepository.findByKindContaining("[\"post\"]")).thenReturn(List.of(plain, errandBase));
		// the plain-post scoping after the errand subtype drop: a base row is an errand
		// iff its ticket (assignment) carries it in references.base.
		when(jdbcTemplate.query(contains("SELECT p.id FROM product p WHERE p.id IN"),
				any(org.springframework.jdbc.core.RowMapper.class), any(UUID.class), any(UUID.class)))
			.thenReturn(List.of(errandBaseProduct));

		List<Post> posts = source.plainPosts();

		assertEquals(List.of(POST_PRODUCT), posts.stream().map(Post::getId).toList());
	}

	@Test
	void plainPostsBySubjectQueriesThePerfContainmentWithLegacyParity() {
		Product post = product(POST_PRODUCT, "[\"post\"]", "Title", "Body", "[7]", "[\"" + SUBJECT_PRODUCT + "\"]",
				null, "{\"tags\":[],\"related\":[]}");
		when(productRepository.findByKindContainingAndSubjectContaining("[\"post\"]", "[\"" + SUBJECT_PRODUCT + "\"]"))
			.thenReturn(List.of(post));

		// the subject's product id IS the filter (no legacy map) - the containment
		// query is per subject product id, the legacy natural order kept in Java.
		List<Post> posts = source.plainPostsBySubject(SUBJECT_PRODUCT);

		assertEquals(List.of(POST_PRODUCT), posts.stream().map(Post::getId).toList());
		assertEquals(SUBJECT_PRODUCT, posts.get(0).getSubjectId());
	}

	@Test
	void plainPostsBySubjectIsEmptyWhenTheSubjectHasNoPosts() {
		assertTrue(source.plainPostsBySubject(subject99).isEmpty());
	}

	@Test
	void plainPostByIdSurfacesTheLegacy404Contract() {
		ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> source.plainPostById(id9));
		assertTrue(ex.getMessage().contains(id9.toString()));
	}

	@Test
	void occasionsMaterializeWindowColorAndLocationFromSpecs() {
		Product occasion = product(OCCASION_PRODUCT, "[\"occasion\"]", "Family dinner", null, null, null, null,
				"{\"start\":\"" + CREATED + "\",\"end\":\"" + CREATED + "\",\"allDay\":false,\"color\":\"#4a90d9\","
						+ "\"location\":\"Kitchen\"}");
		when(productRepository.findByKindContaining("[\"occasion\"]")).thenReturn(List.of(occasion));

		List<OccasionRow> occasions = source.occasions();

		// the occasion's product UUID is its id; the window/color/location come from
		// the registry specs.
		assertEquals(OCCASION_PRODUCT, occasions.get(0).id());
		assertEquals("Family dinner", occasions.get(0).title());
		assertEquals(CREATED, occasions.get(0).startAt());
		assertEquals("#4a90d9", occasions.get(0).color());
		assertEquals("Kitchen", occasions.get(0).location());
	}

	@Test
	void tasksForErrandsMaterializeLegacyCarriersOrderedBySpecsOrder() {
		UUID taskFirst = UUID.randomUUID();
		UUID taskSecond = UUID.randomUUID();
		// Two checklist tasks on the errand's base (fetched out of order - specs.order
		// rules) plus a foreign task that links to another base and must be excluded.
		Product second = product(taskSecond, "[\"task\"]", "Second", null, null, null, "[\"" + errand77 + "\"]",
				"{\"order\":2,\"weight\":5}");
		Product first = product(taskFirst, "[\"task\"]", "First", null, null, null, "[\"" + errand77 + "\"]",
				"{\"order\":1}");
		Product foreign = product(UUID.randomUUID(), "[\"task\"]", "Elsewhere", null, null, null,
				"[\"" + UUID.randomUUID() + "\"]", "{\"order\":1}");
		when(productRepository.findByKindContaining("[\"task\"]")).thenReturn(List.of(second, first, foreign));

		// the errand id IS its post base id (no legacy map) - the tasks link to it.
		Map<UUID, List<ErrandTask>> tasks = source.tasksForErrands(List.of(errand77));

		List<ErrandTask> checklist = tasks.get(errand77);
		assertEquals(List.of(taskFirst, taskSecond), checklist.stream().map(ErrandTask::getId).toList());
		assertEquals("First", checklist.get(0).getText());
		assertEquals(errand77, checklist.get(0).getErrandId());
		assertEquals(1, checklist.get(0).getOrderNumber());
		assertNull(checklist.get(0).getWeight());
		assertEquals(5, checklist.get(1).getWeight());
	}

	@Test
	void subjectsMaterializeFieldsAndPostCountsSpanPostsAndOccasions() {
		Product subject = product(SUBJECT_PRODUCT, "[\"subject\"]", "History", "Past events", null, null, null,
				"{\"color\":\"#e8a33d\",\"order\":2,\"parent\":true}");
		when(productRepository.findByKindContaining("[\"subject\"]")).thenReturn(List.of(subject));

		// the subject's product UUID is its id; the specs carry color/order/parent.
		List<Subject> subjects = source.subjects();
		Subject s = subjects.get(0);
		assertEquals(SUBJECT_PRODUCT, s.getId());
		assertEquals("History", s.getName());
		assertEquals("Past events", s.getDescription());
		assertEquals("#e8a33d", s.getColor());
		assertEquals(2, s.getOrderNumber());
		assertTrue(s.getParent());

		// Counts: one post + one occasion under the subject (the legacy polymorphic
		// count included both classes of base row).
		Product post = product(POST_PRODUCT, "[\"post\"]", "p", null, null, "[\"" + SUBJECT_PRODUCT + "\"]", null,
				"{}");
		Product occasion = product(OCCASION_PRODUCT, "[\"occasion\"]", "o", null, null, "[\"" + SUBJECT_PRODUCT + "\"]",
				null, "{}");
		when(productRepository.findByKindContaining("[\"post\"]")).thenReturn(List.of(post));
		when(productRepository.findByKindContaining("[\"occasion\"]")).thenReturn(List.of(occasion));

		assertEquals(Map.of(SUBJECT_PRODUCT, 2L), source.postCountsBySubject());
		assertEquals(2L, source.postCountForSubject(SUBJECT_PRODUCT));
	}

	@Test
	void questionsOfQuizFollowMemberOrderAndKeepRawOptions() {
		Product quiz = product(QUIZ_PRODUCT, "[\"quiz\"]", "Bank", null, null, null, "{\"members\":[{\"id\":\""
				+ QUESTION_B + "\",\"order\":2},{\"id\":\"" + QUESTION_A + "\",\"order\":1}]}", "{}");
		Product a = product(QUESTION_A, "[\"question\"]", null, "First", null, null, null,
				"{\"type\":\"MATCH\",\"options\":[{\"left\":\"a\",\"right\":\"b\"}],\"scorer\":\"PARTIAL_CREDIT\"}");
		Product b = product(QUESTION_B, "[\"question\"]", null, "Second", null, null, null,
				"{\"type\":\"TEXT\",\"options\":[{\"text\":\"k\",\"score\":1.0}],\"scorer\":\"ALL_OR_NOTHING\"}");
		when(productRepository.findById(QUIZ_PRODUCT)).thenReturn(java.util.Optional.of(quiz));
		when(productRepository.findByIdIn(List.of(QUESTION_A, QUESTION_B))).thenReturn(List.of(b, a));

		// the quiz's product UUID is its id; the members are the question product ids.
		List<QuizQuestion> questions = source.questionsOfQuiz(QUIZ_PRODUCT);

		// Member order (A=1 before B=2), regardless of the fetch order (B first).
		assertEquals(List.of(QUESTION_A, QUESTION_B), questions.stream().map(QuizQuestion::getId).toList());
		assertEquals(QUIZ_PRODUCT, questions.get(0).getQuizId());
		assertEquals("First", questions.get(0).getPrompt());
		assertEquals(QuizQuestionType.MATCH, questions.get(0).getType());
		// The MATCH pairs survive the product round-trip verbatim.
		assertEquals("[{\"left\":\"a\",\"right\":\"b\"}]", questions.get(0).getOptions());
		assertEquals(ScorerStrategy.ALL_OR_NOTHING, questions.get(1).getScorerStrategy());
	}

	@Test
	void quizByIdSurfacesTheLegacy404Contract() {
		when(productRepository.findByKindContaining("[\"quiz\"]")).thenReturn(List.of());

		ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> source.quizById(id9));
		assertTrue(ex.getMessage().contains(id9.toString()));
	}

}

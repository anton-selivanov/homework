package com.homework;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Post;
import com.homework.entity.Product;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.carrier.Subject;
import com.homework.repository.ProductRepository;
import com.homework.carrier.OccasionRow;
import com.homework.service.product.ProductWrites;
import com.homework.productkinds.ProductTypeRegistry;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The product read API (refactor plan step 2.2) end-to-end: {@code /api/product} list/get
 * travels through the full Spring stack (security chain, controller, service, real
 * Postgres) and returns mapped rows — all kinds unfiltered, only the kind's rows
 * filtered, the page windowed, 404/400/401 on the error paths.
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@link ApiSmokeTest}:
 *
 * <pre>
 * mvn test -Dtest=ProductReadApiTest -Dbackend.integration=true
 * </pre>
 *
 * <p>
 * It uses a throwaway database and starts from an empty {@code product} table (the
 * seeders write the legacy tables only), inserting one row per kind itself.
 */
@SpringBootTest
@AutoConfigureMockMvc
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class ProductReadApiTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ProductRepository productRepository;

	@Autowired
	private ProductWrites productWrites;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private final ObjectMapper mapper = new ObjectMapper();

	/**
	 * Register the product-kinds registry kinds — ProductService validates the kind
	 * filter against this.
	 */
	@BeforeAll
	static void bootKinds() {
		ProductTypeRegistry.boot();
	}

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "product_api_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the product read API test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
		// Seeding is off by default (D25); this suite logs in as a seeded account, so opt
		// in.
		registry.add("app.seed.enabled", () -> "true");
		// Isolate upload storage in a throwaway temp dir (see ApiSmokeTest).
		String uploadDir;
		try {
			uploadDir = java.nio.file.Files.createTempDirectory("product_api_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir for the product read API test", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	/**
	 * Each test starts from an empty {@code product} table.
	 *
	 * <p>
	 * Because the read now self-heals ({@code ProductStore.sync()} runs on every
	 * {@code ProductService} read), the seeded legacy content rows must be cleared too —
	 * otherwise they are mirrored into {@code product} during the first read and break
	 * the "only the test's own rows" counts. The seeded {@code user}/{@code person} rows
	 * are kept (this suite logs in as a seeded account; they are not mirrored). Deletes
	 * run in FK order.
	 */
	@BeforeEach
	void cleanContent() {
		cleanContentTables();
	}

	/**
	 * Clears the {@code product} table and its id map, leaving only the login accounts.
	 * The legacy content tables went with their drops (6.1 slices 10–18) —
	 * {@code product} is the only content store now. The id map is created lazily on the
	 * first read/seed-flush; make sure it exists so a test's write-path upserts have a
	 * target, then clear both so each test starts from an empty product store.
	 */
	private void cleanContentTables() {
		jdbcTemplate
			.execute("CREATE TABLE IF NOT EXISTS product_id_map (source_table TEXT NOT NULL, source_id BIGINT NOT NULL,"
					+ " product_id UUID NOT NULL, PRIMARY KEY (source_table, source_id))");
		jdbcTemplate.update("DELETE FROM product");
		jdbcTemplate.update("DELETE FROM product_id_map");
	}

	// ------------------------------------------------------------------
	// list
	// ------------------------------------------------------------------

	/**
	 * GET /api/product returns every row, newest first, mapped into the response shapes
	 * (kinds as a list, authors as id longs, subjects as uuid ids).
	 */
	@Test
	void listReturnsAllProductsNewestFirst() throws Exception {
		String bearer = "Bearer " + login();
		newProduct("[\"post\"]", "oldest post", Instant.parse("2026-01-01T00:00:00Z"));
		newProduct("[\"occasion\"]", "middle occasion", Instant.parse("2026-01-02T00:00:00Z"));
		newProduct("[\"question\"]", "newest question", Instant.parse("2026-01-03T00:00:00Z"));

		String body = mockMvc.perform(get("/api/product").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode page = mapper.readTree(body);
		assertEquals(3, page.get("total").asInt(), "all three rows should be listed");
		assertEquals(3, page.get("items").size());
		assertEquals("newest question", page.get("items").get(0).get("name").asText(), "newest first");
		assertEquals("oldest post", page.get("items").get(2).get("name").asText(), "oldest last");
		assertEquals("post", page.get("items").get(2).get("kinds").get(0).asText(), "kinds map to a list");
		assertEquals(1, page.get("items").get(2).get("authors").get(0).asLong(), "authors map to id longs");
		assertEquals(36, page.get("items").get(0).get("subjects").get(0).asText().length(),
				"subjects map to a list of uuids");
	}

	/**
	 * ?kind= returns only the rows whose kinds list contains the id (JSONB containment),
	 * and ?kind= with an unknown id is a 400, not an empty list.
	 */
	@Test
	void kindFilterReturnsOnlyThatKindAndUnknownKindIs400() throws Exception {
		String bearer = "Bearer " + login();
		newProduct("[\"post\"]", "a post", Instant.parse("2026-01-01T00:00:00Z"));
		newProduct("[\"post\", \"lesson\"]", "a post-lesson", Instant.parse("2026-01-02T00:00:00Z"));
		newProduct("[\"question\"]", "a question", Instant.parse("2026-01-03T00:00:00Z"));

		String filtered = mockMvc
			.perform(get("/api/product").param("kind", "post").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode page = mapper.readTree(filtered);
		assertEquals(2, page.get("total").asInt(), "both post kinds should match; the question must not");
		for (JsonNode item : page.get("items")) {
			boolean isPost = false;
			for (JsonNode k : item.get("kinds")) {
				if ("post".equals(k.asText())) {
					isPost = true;
				}
			}
			assertEquals(true, isPost, "every listed row must contain the requested kind");
		}

		mockMvc.perform(get("/api/product").param("kind", "not-a-kind").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isBadRequest());
	}

	/**
	 * The list is windowed in memory: ?size= returns a page with correct total and
	 * hasMore, and ?page= skips to the right window.
	 */
	@Test
	void listIsPaged() throws Exception {
		String bearer = "Bearer " + login();
		newProduct("[\"post\"]", "first", Instant.parse("2026-01-01T00:00:00Z"));
		newProduct("[\"post\"]", "second", Instant.parse("2026-01-02T00:00:00Z"));
		newProduct("[\"post\"]", "third", Instant.parse("2026-01-03T00:00:00Z"));

		String page0 = mockMvc.perform(get("/api/product").param("size", "2").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode first = mapper.readTree(page0);
		assertEquals(2, first.get("items").size());
		assertEquals(3, first.get("total").asInt());
		assertEquals(true, first.get("hasMore").asBoolean());
		assertEquals("third", first.get("items").get(0).get("name").asText());

		String page1 = mockMvc
			.perform(
					get("/api/product").param("page", "1").param("size", "2").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode second = mapper.readTree(page1);
		assertEquals(1, second.get("items").size(), "the last window holds the remainder");
		assertEquals(false, second.get("hasMore").asBoolean());
		assertEquals("first", second.get("items").get(0).get("name").asText());
	}

	// ------------------------------------------------------------------
	// get by id
	// ------------------------------------------------------------------

	/**
	 * GET /api/product/{id} returns the mapped row for a stored product.
	 */
	@Test
	void getByIdReturnsTheProduct() throws Exception {
		String bearer = "Bearer " + login();
		UUID id = newProduct("[\"question\"]", "lookup me", Instant.parse("2026-01-01T00:00:00Z"));

		mockMvc.perform(get("/api/product/" + id).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.name").value("lookup me"))
			.andExpect(jsonPath("$.kinds[0]").value("question"))
			.andExpect(jsonPath("$.specs").exists())
			.andExpect(jsonPath("$.authors[0]").value(1));
	}

	/**
	 * The step 5.3 id bridge end-to-end: the response carries the legacy id the row was
	 * written under (list and get), the quiz is filed under its subject and lists its
	 * questions as members — and a product row with no legacy source degrades to a null
	 * bridge instead of failing the read.
	 */
	@Test
	void legacyIdBridgesTheProductRowToItsLegacyRow() throws Exception {
		String bearer = "Bearer " + login();

		// The rows go through the write path (the legacy tables went with their drops)
		// — the bridge must resolve the legacy id it writes under.
		Subject physics = new Subject();
		physics.setId(productWrites.nextSubjectId());
		physics.setName("Physics");
		physics.setDescription("mechanics");
		physics.setOrderNumber(1);
		physics.setColor("#f59e0b");
		productWrites.writeSubject(physics);
		UUID quizId = productWrites.nextQuizId();
		Quiz quiz = new Quiz();
		quiz.setId(quizId);
		quiz.setTitle("Bridge quiz bank");
		quiz.setSubjectId(physics.getId());
		productWrites.writeQuiz(quiz);
		QuizQuestion q1 = new QuizQuestion();
		q1.setId(productWrites.nextQuestionId());
		q1.setPrompt("first question");
		q1.setType(QuizQuestionType.TEXT);
		q1.setOptions("[\"k1\"]");
		q1.setScorerStrategy(ScorerStrategy.PARTIAL_CREDIT);
		productWrites.writeQuestion(quizId, q1);
		QuizQuestion q2 = new QuizQuestion();
		q2.setId(productWrites.nextQuestionId());
		q2.setPrompt("second question");
		q2.setType(QuizQuestionType.TEXT);
		q2.setOptions("[\"k2\"]");
		q2.setScorerStrategy(ScorerStrategy.PARTIAL_CREDIT);
		productWrites.writeQuestion(quizId, q2);
		// A product row with no legacy source at all — the bridge is null for it.
		UUID direct = newProduct("[\"post\"]", "direct row", Instant.parse("2026-01-01T00:00:00Z"));

		try {
			String filtered = mockMvc
				.perform(get("/api/product").param("kind", "quiz").header(HttpHeaders.AUTHORIZATION, bearer))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
			JsonNode page = mapper.readTree(filtered);
			assertEquals(1, page.get("total").asInt(), "the mirrored quiz is listed");
			JsonNode quizNode = page.get("items").get(0);
			assertEquals(quizId.toString(), quizNode.get("legacyId").asText(),
					"the bridge resolves the legacy quiz id");
			assertEquals(1, quizNode.get("subjects").size(), "filed under the mirrored subject");
			assertEquals(2, quizNode.get("references").path("members").size(), "the two questions are its members");

			// The get-by-id path stamps the same bridge.
			String got = mockMvc
				.perform(get("/api/product/" + quizNode.get("id").asText()).header(HttpHeaders.AUTHORIZATION, bearer))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
			assertEquals(quizId.toString(), mapper.readTree(got).get("legacyId").asText());

			// Under the identity mapping every product row is its own legacy id (there is
			// no longer a "no legacy source" null case) — the direct row reads back its
			// own id.
			String directBody = mockMvc.perform(get("/api/product/" + direct).header(HttpHeaders.AUTHORIZATION, bearer))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
			assertEquals(direct.toString(), mapper.readTree(directBody).get("legacyId").asText());
		}
		finally {
			// Clear this test's legacy content + map (the next test's @BeforeEach does
			// the
			// same in FK order; this keeps the suite clean if this test is the last one).
			cleanContentTables();
		}
	}

	/**
	 * The home-feed read surface (step 5.3, slice 2): the subject filter resolves the
	 * legacy subject id through the id map to the containment query (only that subject's
	 * rows; an unmapped subject degrades to an empty list — the legacy subject-list
	 * parity), and the first author's display name is resolved server-side (the
	 * viewer-aware rule — readers have no person-list API).
	 */
	@Test
	void subjectFilterAndAuthorName() throws Exception {
		String bearer = "Bearer " + login();

		// The rows go through the write path (the legacy tables went with their drops).
		Subject physics = new Subject();
		physics.setId(productWrites.nextSubjectId());
		physics.setName("Physics");
		physics.setDescription("mechanics");
		physics.setOrderNumber(1);
		physics.setColor("#f59e0b");
		productWrites.writeSubject(physics);
		Subject history = new Subject();
		history.setId(productWrites.nextSubjectId());
		history.setName("History");
		history.setDescription("eras");
		history.setOrderNumber(2);
		history.setColor("#3b82f6");
		productWrites.writeSubject(history);
		long now = System.currentTimeMillis() / 1000;
		Post physicsPost = new Post();
		physicsPost.setId(productWrites.nextPostId());
		physicsPost.setTitle("Physics post");
		physicsPost.setContent("body");
		physicsPost.setAuthorId(1L);
		physicsPost.setSubjectId(physics.getId());
		physicsPost.setCreatedAt(Instant.now());
		physicsPost.setUpdatedAt(Instant.now());
		productWrites.writePost(physicsPost);
		Post historyPost = new Post();
		historyPost.setId(productWrites.nextPostId());
		historyPost.setTitle("History post");
		historyPost.setContent("body");
		historyPost.setAuthorId(1L);
		historyPost.setSubjectId(history.getId());
		historyPost.setCreatedAt(Instant.now());
		historyPost.setUpdatedAt(Instant.now());
		productWrites.writePost(historyPost);

		// Both mirrored posts are listed, and the first author's display name is
		// resolved.
		String all = mockMvc
			.perform(get("/api/product").param("kind", "post").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode allPage = mapper.readTree(all);
		assertEquals(2, allPage.get("total").asInt(), "both mirrored posts are listed");
		JsonNode any = allPage.get("items").get(0);
		assertEquals("alice", any.get("authorName").asText(), "the first author's display name is resolved");
		assertEquals(1, any.get("authors").get(0).asLong(), "the author id is preserved");

		// The subject filter narrows to that subject's rows only (legacy id → id map →
		// GIN).
		String physicsOnly = mockMvc
			.perform(get("/api/product").param("kind", "post")
				.param("subjectId", String.valueOf(physics.getId()))
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode physicsPage = mapper.readTree(physicsOnly);
		assertEquals(1, physicsPage.get("total").asInt(), "only the subject's rows");
		assertEquals("Physics post", physicsPage.get("items").get(0).get("name").asText());

		// An unmapped subject degrades to an empty list (the legacy subject-list parity).
		mockMvc
			.perform(get("/api/product").param("kind", "post")
				.param("subjectId", UUID.randomUUID().toString())
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.total").value(0));
	}

	/**
	 * Parent/kid subject visibility (step 5.3, slice 3): the product list applies the
	 * same rule the legacy content lists do — for a restricted reader, rows filed under a
	 * parent subject are hidden (the by-id read of one is a 403) — while the unrestricted
	 * viewer sees every row.
	 */
	@Test
	void restrictedReadersDoNotSeeParentSubjectContent() throws Exception {
		String admin = "Bearer " + loginAs("alice");
		String reader = "Bearer " + loginAs("reader"); // a seeded kid (not a parent, not
														// an admin)

		// The rows go through the write path (the legacy tables went with their drops):
		// a parent subject + an open subject, each with a post filed under it.
		Subject parentOnly = new Subject();
		parentOnly.setId(productWrites.nextSubjectId());
		parentOnly.setName("Parent only");
		parentOnly.setDescription("hidden");
		parentOnly.setOrderNumber(1);
		parentOnly.setColor("#000000");
		parentOnly.setParent(true);
		productWrites.writeSubject(parentOnly);
		UUID parentSubject = parentOnly.getId();
		Subject openSubjectRow = new Subject();
		openSubjectRow.setId(productWrites.nextSubjectId());
		openSubjectRow.setName("Open");
		openSubjectRow.setDescription("open");
		openSubjectRow.setOrderNumber(2);
		openSubjectRow.setColor("#3b82f6");
		productWrites.writeSubject(openSubjectRow);
		UUID openSubject = openSubjectRow.getId();
		writePostUnder("Hidden post", "hidden", parentSubject);
		writePostUnder("Open post", "open", openSubject);

		// The restricted reader sees only the open-subject row (the legacy list parity).
		String readerView = mockMvc
			.perform(get("/api/product").param("kind", "post").header(HttpHeaders.AUTHORIZATION, reader))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode readerPage = mapper.readTree(readerView);
		assertEquals(1, readerPage.get("total").asInt(), "the parent-subject row is hidden");
		assertEquals("Open post", readerPage.get("items").get(0).get("name").asText());

		// The unrestricted viewer sees both rows.
		String adminView = mockMvc
			.perform(get("/api/product").param("kind", "post").header(HttpHeaders.AUTHORIZATION, admin))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode adminPage = mapper.readTree(adminView);
		assertEquals(2, adminPage.get("total").asInt(), "the unrestricted viewer sees every row");

		// The by-id read of the hidden row is a 403 for the reader, a 200 for the viewer.
		String hiddenId = null;
		for (JsonNode item : adminPage.get("items")) {
			if ("Hidden post".equals(item.get("name").asText())) {
				hiddenId = item.get("id").asText();
			}
		}
		assertNotNull(hiddenId);
		mockMvc.perform(get("/api/product/" + hiddenId).header(HttpHeaders.AUTHORIZATION, reader))
			.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/product/" + hiddenId).header(HttpHeaders.AUTHORIZATION, admin))
			.andExpect(status().isOk());
	}

	/**
	 * A missing id is a 404, and an unauthenticated request is a 401.
	 */
	@Test
	void errorPaths() throws Exception {
		String bearer = "Bearer " + login();
		mockMvc.perform(get("/api/product/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/product")).andExpect(status().isUnauthorized());
	}

	/**
	 * The by-legacy-id read (step 5.3, slice 4 — the detail/edit pages' fetch): a legacy
	 * post + occasion pair (the occasion is the subtype row on the base post, same id) is
	 * mirrored on read and resolves through its legacy id; the kind picks the row (a
	 * plain post's id asked as an occasion is a 404, as a post a 200); unmapped ids are
	 * 404, unknown kinds 400, unauthenticated 401.
	 */
	@Test
	void occasionByLegacyIdReads() throws Exception {
		String bearer = "Bearer " + login();

		// The rows go through the write path (the legacy tables went with their drops).
		Subject kitchen = new Subject();
		kitchen.setId(productWrites.nextSubjectId());
		kitchen.setName("Kitchen");
		kitchen.setDescription("home stuff");
		kitchen.setOrderNumber(1);
		kitchen.setColor("#f59e0b");
		productWrites.writeSubject(kitchen);
		UUID subjectId = kitchen.getId();

		// The occasion (product-primary): the write path files it as an ["occasion"]
		// product under its stable mapped id (the base row's id), with the window in
		// specs.
		UUID occasionPostId = productWrites.nextPostId();
		productWrites.writeOccasion(new OccasionRow(occasionPostId, "Birthday", "bring the cake", 1L, subjectId,
				Instant.now(), Instant.now(), Instant.parse("2026-11-20T17:00:00Z"),
				Instant.parse("2026-11-20T20:00:00Z"), "#4a90d9", "Kitchen"));
		// A plain post (no subtype) — its id must not resolve as an occasion.
		UUID plainPostId = productWrites.nextPostId();
		Post notes = new Post();
		notes.setId(plainPostId);
		notes.setTitle("Notes");
		notes.setContent("just a post");
		notes.setAuthorId(1L);
		notes.setSubjectId(subjectId);
		notes.setCreatedAt(Instant.now());
		notes.setUpdatedAt(Instant.now());
		productWrites.writePost(notes);

		// The occasion row: mirrored on the read, resolved through its legacy id,
		// the occasion's window in specs, the bridge stamping the legacy id.
		String got = mockMvc
			.perform(get("/api/product/legacy/" + occasionPostId).param("kind", "occasion")
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode occasion = mapper.readTree(got);
		assertEquals("Birthday", occasion.get("name").asText());
		assertEquals("occasion", occasion.get("kinds").get(0).asText());
		assertEquals(occasionPostId.toString(), occasion.get("legacyId").asText(), "the bridge stamps the legacy id");
		assertEquals("bring the cake", occasion.get("body").asText(), "the base row's content is the body");
		assertEquals("Kitchen", occasion.get("specs").path("location").asText(), "the window is in specs");
		assertEquals(1, occasion.path("authors").get(0).asInt(), "the base row's author is preserved");
		assertTrue(occasion.path("authorName").isTextual(), "the first author's display name is resolved");

		// The kind picks the row: the plain post's id is a 404 as an occasion, a 200 as a
		// post.
		mockMvc
			.perform(get("/api/product/legacy/" + plainPostId).param("kind", "occasion")
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isNotFound());
		mockMvc
			.perform(get("/api/product/legacy/" + plainPostId).param("kind", "post")
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk());

		// Unmapped legacy id → 404; unknown kind → 400; unauthenticated → 401.
		mockMvc
			.perform(get("/api/product/legacy/" + UUID.randomUUID()).param("kind", "occasion")
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isNotFound());
		mockMvc
			.perform(get("/api/product/legacy/" + occasionPostId).param("kind", "not-a-kind")
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isBadRequest());
		mockMvc.perform(get("/api/product/legacy/" + occasionPostId).param("kind", "occasion"))
			.andExpect(status().isUnauthorized());
	}

	/**
	 * The comment section's read (step 5.3, the comment slice): legacy comment posts —
	 * base {@code post} rows with the leading {@code [Re](...)} link — are mirrored on
	 * read and composed into the parent's comment list: the top-level comments (the links
	 * naming the parent) + their nested replies, oldest first. A comment aimed at an
	 * *errand* with the same id is a different parent (the kind discriminates) and stays
	 * out; unknown/missing {@code parentKind} and a missing {@code parentId} are 400, an
	 * unmapped parent an empty page, unauthenticated 401.
	 */
	@Test
	void commentsForAPostParent() throws Exception {
		String bearer = "Bearer " + login();

		// The comment section is plain post rows (the legacy tables went with their
		// drops — they are written through the write path now): the [Re](...) link at the
		// start of the body names the parent (the nested reply names the comment it
		// replies to). Explicit increasing stamps keep the "oldest first" order.
		UUID parentPostId = productWrites.nextPostId();
		commentPost(parentPostId, "Homework", "do the homework", Instant.parse("2026-01-01T00:00:00Z"));
		UUID topCommentId = productWrites.nextPostId();
		commentPost(topCommentId, "Re: Homework", "[Re](/posts/" + parentPostId + ")\n\nGreat question!",
				Instant.parse("2026-01-02T00:00:00Z"));
		UUID replyId = productWrites.nextPostId();
		commentPost(replyId, "Re: Homework", "[Re](/posts/" + topCommentId + ")\n\nNice reply",
				Instant.parse("2026-01-03T00:00:00Z"));
		// A plain post (not a comment) and a comment aimed at an *errand* (a different
		// parent — the kind discriminates) that must not join the list.
		commentPost(productWrites.nextPostId(), "Notes", "just a post", Instant.parse("2026-01-04T00:00:00Z"));
		commentPost(productWrites.nextPostId(), "Re: errand", "[Re](/errands/" + topCommentId + ")\n\nno",
				Instant.parse("2026-01-05T00:00:00Z"));
		String got = mockMvc
			.perform(get("/api/product/comments").param("parentKind", "post")
				.param("parentId", String.valueOf(parentPostId))
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode page = mapper.readTree(got);
		assertEquals(2, page.get("total").asInt(),
				"the top-level comment + its reply; the plain post and the errand comment stay out");
		assertEquals(topCommentId.toString(), page.get("items").get(0).get("legacyId").asText(),
				"the bridge stamps the legacy id");
		assertEquals("[Re](/posts/" + parentPostId + ")\n\nGreat question!",
				page.get("items").get(0).get("body").asText(),
				"the body carries the [Re] link (the FE strips it for display)");
		assertEquals(replyId.toString(), page.get("items").get(1).get("legacyId").asText(),
				"the nested reply is included, oldest first");
		assertTrue(page.get("items").get(0).path("authorName").isTextual(),
				"the first author's display name is resolved");

		// Unknown / missing parentKind and a missing parentId are 400, an unmapped parent
		// an empty page, unauthenticated a 401.
		mockMvc
			.perform(get("/api/product/comments").param("parentKind", "question")
				.param("parentId", "1")
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isBadRequest());
		mockMvc
			.perform(get("/api/product/comments").param("parentKind", "post").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isBadRequest());
		String empty = mockMvc
			.perform(get("/api/product/comments").param("parentKind", "post")
				.param("parentId", UUID.randomUUID().toString())
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertEquals(0, mapper.readTree(empty).get("total").asInt(), "an unmapped parent returns an empty page");
		mockMvc.perform(get("/api/product/comments").param("parentKind", "post").param("parentId", "1"))
			.andExpect(status().isUnauthorized());
	}

	/**
	 * Files a plain post under the given subject via the write path (subject-visibility
	 * fixtures).
	 */
	private void writePostUnder(String title, String content, UUID subjectId) {
		Post p = new Post();
		p.setId(productWrites.nextPostId());
		p.setTitle(title);
		p.setContent(content);
		p.setAuthorId(1L);
		p.setSubjectId(subjectId);
		p.setCreatedAt(Instant.now());
		p.setUpdatedAt(Instant.now());
		productWrites.writePost(p);
	}

	/**
	 * Files a plain post (a ["post"] product) under the given legacy id — the comment
	 * fixtures.
	 */
	private void commentPost(UUID legacyId, String title, String body, Instant created) {
		Post p = new Post();
		p.setId(legacyId);
		p.setTitle(title);
		p.setContent(body);
		p.setAuthorId(1L);
		p.setCreatedAt(created);
		p.setUpdatedAt(created);
		productWrites.writePost(p);
	}

	/** Insert one product row with a controlled created timestamp; returns its id. */
	private UUID newProduct(String kindsJson, String name, Instant created) {
		Product p = new Product();
		p.setKinds(kindsJson);
		p.setName(name);
		p.setBody("body of " + name);
		p.setAuthors("[1]");
		p.setSubjects("[\"" + UUID.randomUUID() + "\"]");
		p.setReferences(null);
		p.setSpecs("{}");
		p.setCreated(created);
		p.setUpdated(created);
		productRepository.saveAndFlush(p);
		return p.getId();
	}

	/**
	 * Log in as the seeded alice account and return a JWT token (same convention as
	 * ApiSmokeTest).
	 */
	private String login() throws Exception {
		return loginAs("alice");
	}

	/**
	 * Log in as a seeded account and return a JWT token (the seeded initial passwords:
	 * {@code 111111} for the staff, {@code password} for the reader).
	 */
	private String loginAs(String username) throws Exception {
		String password = "reader".equals(username) ? "password" : "111111";
		String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
		String responseBody = mockMvc.perform(post("/api/auth/login").contentType("application/json").content(body))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String token = mapper.readTree(responseBody).path("token").asText(null);
		if (token == null || token.isBlank()) {
			throw new IllegalStateException("Expected a token in the login response body");
		}
		return token;
	}

}

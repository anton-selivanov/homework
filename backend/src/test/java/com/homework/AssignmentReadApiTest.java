package com.homework;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Assignment;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Post;
import com.homework.repository.AssignmentRepository;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.product.ProductWrites;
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
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The assignment read API (refactor plan step 5.3 prerequisite) end-to-end:
 * {@code /api/assignment} list/get travels through the full Spring stack (security chain,
 * controller, service, real Postgres) and returns mapped rows — all unfiltered, the
 * kind/assignee filters narrowing, the page windowed, 404/401/403 on the error paths
 * (staff-only, like the errand reads it re-points).
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@link ProductReadApiTest}:
 *
 * <pre>
 * mvn test -Dtest=AssignmentReadApiTest -Dbackend.integration=true
 * </pre>
 *
 * <p>
 * It uses a throwaway database (ddl-auto create-drop creates {@code assignment} and
 * {@code person}; the seeders + backfill provide the login account and person rows), and
 * each test starts from an empty {@code assignment} table.
 */
@SpringBootTest
@AutoConfigureMockMvc
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class AssignmentReadApiTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private AssignmentRepository assignmentRepository;

	@Autowired
	private ProductWrites productWrites;

	@Autowired
	private AssignmentWrites assignmentWrites;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private final ObjectMapper mapper = new ObjectMapper();

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "assignment_api_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the assignment read API test", e);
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
			uploadDir = java.nio.file.Files.createTempDirectory("assignment_api_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir for the assignment read API test", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	/**
	 * Each test starts from an empty assignment table — the legacy errand / task tables
	 * went with their drops (6.1 slices), so the {@code assignment} table and its id
	 * bridge are the only errand store now. The bridge is created lazily by the write
	 * path / read mirror; make sure it exists so the clean has a target, then clear both.
	 */
	@BeforeEach
	void cleanAssignments() {
		jdbcTemplate.update("DELETE FROM assignment");
		jdbcTemplate.execute("CREATE TABLE IF NOT EXISTS assignment_id_map (errand_id BIGINT NOT NULL,"
				+ " assignment_id UUID NOT NULL, PRIMARY KEY (errand_id))");
		jdbcTemplate.update("DELETE FROM assignment_id_map");
	}

	// ------------------------------------------------------------------
	// list
	// ------------------------------------------------------------------

	/**
	 * GET /api/assignment returns every row, newest first, mapped into the response
	 * shapes (kinds as a list, authors as id longs, references as a raw JSON list,
	 * assignee as an id long, specs as a raw JSON object).
	 */
	@Test
	void listReturnsAllAssignmentsNewestFirst() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		Long person = firstPersonId();
		newAssignment("[\"habit\"]", "water the plants", person, "[\"" + UUID.randomUUID() + "\"]", "{}",
				Instant.parse("2026-01-01T00:00:00Z"));
		newAssignment("[\"quiz-take\"]", "math quiz", person, null, "{\"due\":\"2026-01-02\"}",
				Instant.parse("2026-01-02T00:00:00Z"));
		newAssignment("[\"task-do\"]", "write the essay", person, null, null, Instant.parse("2026-01-03T00:00:00Z"));

		String body = mockMvc.perform(get("/api/assignment").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode page = mapper.readTree(body);
		assertEquals(3, page.get("total").asInt(), "all three rows should be listed");
		assertEquals(3, page.get("items").size());
		assertEquals("write the essay", page.get("items").get(0).get("name").asText(), "newest first");
		assertEquals("water the plants", page.get("items").get(2).get("name").asText(), "oldest last");
		assertEquals("habit", page.get("items").get(2).get("kinds").get(0).asText(), "kinds map to a list");
		assertEquals(person, page.get("items").get(2).get("assignee").asLong(), "assignee maps to an id long");
		assertEquals(1, page.get("items").get(2).get("references").size(), "references map to a raw JSON list");
		assertEquals("2026-01-02", page.get("items").get(1).get("specs").get("due").asText(), "specs stay raw JSON");
		assertEquals(page.get("items").get(0).path("specs").isNull(), true,
				"a missing specs maps to null, not an error");
	}

	/**
	 * ?kind= returns only the rows whose kinds list contains the id, and ?assignee=
	 * narrows to the rows held by that person — independently and combined.
	 */
	@Test
	void kindAndAssigneeFiltersNarrowTheList() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		Long alice = firstPersonId();
		Long bob = secondPersonId();
		newAssignment("[\"habit\"]", "alice habit", alice, null, null, Instant.parse("2026-01-01T00:00:00Z"));
		newAssignment("[\"habit\"]", "bob habit", bob, null, null, Instant.parse("2026-01-02T00:00:00Z"));
		newAssignment("[\"quiz-take\"]", "alice quiz", alice, null, null, Instant.parse("2026-01-03T00:00:00Z"));

		assertEqualsTotal(
				mockMvc.perform(get("/api/assignment").param("kind", "habit").header(HttpHeaders.AUTHORIZATION, bearer))
					.andExpect(status().isOk())
					.andReturn()
					.getResponse()
					.getContentAsString(),
				2, "both habit rows, not the quiz-take");
		assertEqualsTotal(mockMvc
			.perform(get("/api/assignment").param("assignee", String.valueOf(alice))
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(), 2, "both of alice's rows, not bob's");
		assertEqualsTotal(mockMvc
			.perform(get("/api/assignment").param("kind", "habit")
				.param("assignee", String.valueOf(bob))
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(), 1, "kind + assignee combine: only bob's habit");
	}

	/**
	 * The list is windowed in memory: ?size= returns a page with correct total and
	 * hasMore, and ?page= skips to the right window.
	 */
	@Test
	void listIsPaged() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		Long person = firstPersonId();
		newAssignment("[\"task-do\"]", "first", person, null, null, Instant.parse("2026-01-01T00:00:00Z"));
		newAssignment("[\"task-do\"]", "second", person, null, null, Instant.parse("2026-01-02T00:00:00Z"));
		newAssignment("[\"task-do\"]", "third", person, null, null, Instant.parse("2026-01-03T00:00:00Z"));

		String page0 = mockMvc
			.perform(get("/api/assignment").param("size", "2").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode first = mapper.readTree(page0);
		assertEquals(2, first.get("items").size());
		assertEquals(3, first.get("total").asInt());
		assertEquals(true, first.get("hasMore").asBoolean());
		assertEquals("third", first.get("items").get(0).get("name").asText());

		String page1 = mockMvc.perform(
				get("/api/assignment").param("page", "1").param("size", "2").header(HttpHeaders.AUTHORIZATION, bearer))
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
	 * GET /api/assignment/{id} returns the mapped row for a stored assignment.
	 */
	@Test
	void getByIdReturnsTheAssignment() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		Long person = firstPersonId();
		UUID id = newAssignment("[\"quiz-take\"]", "lookup me", person, null, "{\"due\":\"2026-06-01\"}",
				Instant.parse("2026-01-01T00:00:00Z"));

		mockMvc.perform(get("/api/assignment/" + id).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.name").value("lookup me"))
			.andExpect(jsonPath("$.kinds[0]").value("quiz-take"))
			.andExpect(jsonPath("$.assignee").value(person.intValue()))
			.andExpect(jsonPath("$.specs.due").value("2026-06-01"));
	}

	/**
	 * Rows the mirror mapped from a legacy errand come back with the {@code legacyId}
	 * bridge (the frontend still navigates and deletes by it while the write path travels
	 * the legacy endpoints); a row without a legacy source degrades to a null bridge id.
	 */
	@Test
	void listBridgesTheLegacyErrandIdsAndDegradesUnmappedRows() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		Long person = firstPersonId();
		// A legacy errand, written through the write path (the legacy errand / post
		// tables went with their drops) — its ticket + id bridge come back in the read.
		UUID postId = writeLegacyErrand(ErrandKind.SIMPLE, "legacy errand base", person);
		newAssignment("[\"task-do\"]", "no legacy source", person, null, null, Instant.parse("2026-01-03T00:00:00Z"));

		String body = mockMvc.perform(get("/api/assignment").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode page = mapper.readTree(body);
		JsonNode bridged = null;
		JsonNode direct = null;
		for (JsonNode item : page.get("items")) {
			if (item.get("name").asText().equals("legacy errand base")) {
				bridged = item;
			}
			if (item.get("name").asText().equals("no legacy source")) {
				direct = item;
			}
		}
		assertNotNull(bridged, "the legacy errand is mirrored into the read model on the read");
		assertEquals(postId.toString(), bridged.get("legacyId").asText(), "the bridge id is the legacy errand id");
		assertTrue(direct.get("legacyId").isNull(), "a row without a legacy source degrades to a null bridge id");
	}

	/**
	 * GET /api/assignment/legacy/{id} resolves the stable assignment id through the
	 * reverse id bridge (the slice 6 detail read: the route still carries the legacy id)
	 * and returns the mirrored row with the bridge stamped; an unmapped legacy id is a
	 * 404.
	 */
	@Test
	void getByBaseProductIdResolvesTheTicketAnd404sUnmappedBases() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		Long person = firstPersonId();
		// A legacy errand, written through the write path (the legacy tables went with
		// their drops) — HABIT maps to the "habit" kind and the bridge carries the id.
		UUID postId = writeLegacyErrand(ErrandKind.HABIT, "legacy detail base", person);

		mockMvc.perform(get("/api/assignment/legacy/" + postId).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.name").value("legacy detail base"))
			.andExpect(jsonPath("$.kinds[0]").value("habit"))
			.andExpect(jsonPath("$.legacyId").value(postId.toString()));

		mockMvc.perform(get("/api/assignment/legacy/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isNotFound());
	}

	@Test
	void errorPaths() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		mockMvc.perform(get("/api/assignment/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/assignment")).andExpect(status().isUnauthorized());
		String reader = "Bearer " + login("reader", "password");
		mockMvc.perform(get("/api/assignment").header(HttpHeaders.AUTHORIZATION, reader))
			.andExpect(status().isForbidden());
	}

	/** Insert one assignment row with a controlled created timestamp; returns its id. */
	private UUID newAssignment(String kindsJson, String name, Long assignee, String references, String specs,
			Instant created) {
		Assignment a = new Assignment();
		a.setKinds(kindsJson);
		a.setName(name);
		a.setAuthors("[1]");
		a.setReferences(references);
		a.setAssignee(assignee);
		a.setSpecs(specs);
		a.setCreated(created);
		a.setUpdated(created);
		assignmentRepository.saveAndFlush(a);
		return a.getId();
	}

	/**
	 * Creates a legacy-bridged errand through the write path: its base post row (mirrored
	 * into the product table + id map by the write path) and its ticket — the ticket's
	 * {@code references.base} link is what the read path resolves the legacy id by.
	 * Returns the legacy id (the base row's id).
	 */
	private UUID writeLegacyErrand(ErrandKind kind, String title, Long assignee) {
		UUID id = productWrites.nextPostId();
		Instant now = Instant.now();
		Post base = new Post();
		base.setId(id);
		base.setTitle(title);
		base.setAuthorId(assignee);
		base.setCreatedAt(now);
		base.setUpdatedAt(now);
		productWrites.writePost(base);
		Errand errand = new Errand();
		errand.setId(id);
		errand.setKind(kind);
		errand.setAssigneeId(assignee);
		errand.setTitle(title);
		errand.setAuthorId(assignee);
		errand.setCreatedAt(now);
		errand.setUpdatedAt(now);
		assignmentWrites.writeErrand(errand);
		return id;
	}

	private void assertEqualsTotal(String pageJson, int expected, String message) throws Exception {
		assertEquals(expected, mapper.readTree(pageJson).get("total").asInt(), message);
	}

	private Long firstPersonId() {
		List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM person ORDER BY id", Long.class);
		return ids.get(0);
	}

	private Long secondPersonId() {
		List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM person ORDER BY id", Long.class);
		return ids.get(1);
	}

	/**
	 * Log in as a seeded account and return a JWT token (same convention as
	 * ApiSmokeTest).
	 */
	private String login(String username, String password) throws Exception {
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

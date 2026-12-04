package com.homework;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Record;
import com.homework.repository.RecordRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The record read API (refactor plan step 5.3 prerequisite) end-to-end:
 * {@code /api/record} list/get travels through the full Spring stack (security chain,
 * controller, service, real Postgres) and returns mapped rows — all unfiltered, the
 * event/actor filters narrowing, the page windowed, 404/401/403 on the error paths
 * (staff-only, like the legacy progress reads it re-points).
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@link ProductReadApiTest}:
 *
 * <pre>
 * mvn test -Dtest=RecordReadApiTest -Dbackend.integration=true
 * </pre>
 *
 * <p>
 * It uses a throwaway database (ddl-auto create-drop creates {@code record} and
 * {@code person}; the seeders + backfill provide the login account and person rows), and
 * each test starts from an empty {@code record} table.
 */
@SpringBootTest
@AutoConfigureMockMvc
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class RecordReadApiTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RecordRepository recordRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private final ObjectMapper mapper = new ObjectMapper();

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "record_api_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the record read API test", e);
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
			uploadDir = java.nio.file.Files.createTempDirectory("record_api_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir for the record read API test", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	/**
	 * Each test starts from an empty {@code record} table. The {@code @BeforeEach} sweep
	 * covers the previous test's rows; each test additionally clears right after
	 * authenticating — since the audit trail moved to {@code record} (slice 8), the login
	 * itself appends the audit row for that login, and the token is already in hand when
	 * the sweep runs.
	 */
	@BeforeEach
	void cleanRecords() {
		jdbcTemplate.update("DELETE FROM record");
	}

	// ------------------------------------------------------------------
	// list
	// ------------------------------------------------------------------

	/**
	 * GET /api/record returns every row, most recent first, mapped into the response
	 * shapes (event as a string, actor as an id long or null, details as a raw JSON
	 * object).
	 */
	@Test
	void listReturnsAllRecordsMostRecentFirst() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		cleanRecords(); // the login's own audit row landed after the @BeforeEach sweep
		Long person = firstPersonId();
		newRecord("score", person, "{\"points\":8,\"correct\":4,\"total\":5}", Instant.parse("2026-01-01T00:00:00Z"));
		newRecord("completion", person, "{\"assignmentId\":\"abc\"}", Instant.parse("2026-01-02T00:00:00Z"));
		newRecord("submission", null, "{}", Instant.parse("2026-01-03T00:00:00Z"));

		String body = mockMvc.perform(get("/api/record").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode page = mapper.readTree(body);
		assertEquals(3, page.get("total").asInt(), "all three rows should be listed");
		assertEquals(3, page.get("items").size());
		assertEquals("submission", page.get("items").get(0).get("event").asText(), "most recent first");
		assertEquals("score", page.get("items").get(2).get("event").asText(), "oldest last");
		assertEquals(person, page.get("items").get(2).get("actor").asLong(), "actor maps to an id long");
		assertEquals(8, page.get("items").get(2).get("details").get("points").asInt(), "details stay raw JSON");
		assertEquals(page.get("items").get(0).path("actor").isNull(), true,
				"a system event's null actor maps to null, not an error");
	}

	/**
	 * ?event= returns only the rows with that fact name, and ?actor= narrows to the rows
	 * acted on by that person — independently and combined.
	 */
	@Test
	void eventAndActorFiltersNarrowTheList() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		cleanRecords(); // the login's own audit row landed after the @BeforeEach sweep
		Long alice = firstPersonId();
		Long bob = secondPersonId();
		newRecord("score", alice, "{}", Instant.parse("2026-01-01T00:00:00Z"));
		newRecord("score", bob, "{}", Instant.parse("2026-01-02T00:00:00Z"));
		newRecord("completion", alice, "{}", Instant.parse("2026-01-03T00:00:00Z"));

		assertEqualsTotal(
				mockMvc.perform(get("/api/record").param("event", "score").header(HttpHeaders.AUTHORIZATION, bearer))
					.andExpect(status().isOk())
					.andReturn()
					.getResponse()
					.getContentAsString(),
				2, "both score rows, not the completion");
		assertEqualsTotal(mockMvc
			.perform(get("/api/record").param("actor", String.valueOf(alice)).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(), 2, "both of alice's rows, not bob's");
		assertEqualsTotal(mockMvc
			.perform(get("/api/record").param("event", "score")
				.param("actor", String.valueOf(bob))
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString(), 1, "event + actor combine: only bob's score");
	}

	/**
	 * The list is windowed in memory: ?size= returns a page with correct total and
	 * hasMore, and ?page= skips to the right window.
	 */
	@Test
	void listIsPaged() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		cleanRecords(); // the login's own audit row landed after the @BeforeEach sweep
		Long person = firstPersonId();
		newRecord("completion", person, "{}", Instant.parse("2026-01-01T00:00:00Z"));
		newRecord("completion", person, "{}", Instant.parse("2026-01-02T00:00:00Z"));
		newRecord("completion", person, "{}", Instant.parse("2026-01-03T00:00:00Z"));

		String page0 = mockMvc.perform(get("/api/record").param("size", "2").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode first = mapper.readTree(page0);
		assertEquals(2, first.get("items").size());
		assertEquals(3, first.get("total").asInt());
		assertEquals(true, first.get("hasMore").asBoolean());

		String page1 = mockMvc
			.perform(get("/api/record").param("page", "1").param("size", "2").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		JsonNode second = mapper.readTree(page1);
		assertEquals(1, second.get("items").size(), "the last window holds the remainder");
		assertEquals(false, second.get("hasMore").asBoolean());
	}

	/**
	 * ?assignment= returns only the rows whose {@code details.assignmentId} names that
	 * assignment (the slice 6 detail read — the fact's thing-edge is data, D9/P6); a row
	 * whose details name another assignment, or carry none at all, falls away.
	 */
	@Test
	void listFiltersByTheAssignmentNamedInDetails() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		cleanRecords(); // the login's own audit row landed after the @BeforeEach sweep
		Long person = firstPersonId();
		UUID mine = UUID.randomUUID();
		UUID other = UUID.randomUUID();
		newRecord("state", person, "{\"score\":3,\"total\":7,\"assignmentId\":\"" + mine + "\"}",
				Instant.parse("2026-01-01T00:00:00Z"));
		newRecord("state", person, "{\"score\":1,\"total\":2,\"assignmentId\":\"" + other + "\"}",
				Instant.parse("2026-01-02T00:00:00Z"));
		newRecord("action", null, "{\"note\":\"audit\"}", Instant.parse("2026-01-03T00:00:00Z"));

		String body = mockMvc
			.perform(get("/api/record").param("assignment", mine.toString()).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertEqualsTotal(body, 1, "only the fact naming the assignment survives the filter");
	}

	// ------------------------------------------------------------------

	// ------------------------------------------------------------------
	// get by id
	// ------------------------------------------------------------------

	/**
	 * GET /api/record/{id} returns the mapped row for a stored record.
	 */
	@Test
	void getByIdReturnsTheRecord() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		Long person = firstPersonId();
		UUID id = newRecord("score", person, "{\"points\":9,\"pass\":true}", Instant.parse("2026-01-01T00:00:00Z"));

		mockMvc.perform(get("/api/record/" + id).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.event").value("score"))
			.andExpect(jsonPath("$.actor").value(person.intValue()))
			.andExpect(jsonPath("$.details.points").value(9));
	}

	/**
	 * A missing id is a 404, an unauthenticated request is a 401, and a READER (outside
	 * the staff-only domain) is a 403.
	 */
	@Test
	void errorPaths() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		mockMvc.perform(get("/api/record/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/record")).andExpect(status().isUnauthorized());
		String reader = "Bearer " + login("reader", "password");
		mockMvc.perform(get("/api/record").header(HttpHeaders.AUTHORIZATION, reader)).andExpect(status().isForbidden());
	}

	/** Insert one record row with a controlled occurred timestamp; returns its id. */
	private UUID newRecord(String event, Long actor, String details, Instant occurred) {
		Record r = new Record();
		r.setEvent(event);
		r.setActor(actor);
		r.setDetails(details);
		r.setOccurred(occurred);
		recordRepository.saveAndFlush(r);
		return r.getId();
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

package com.homework;

import com.homework.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end smoke test across the API boundary.
 *
 * <p>
 * This is a single seam that catches the class of bugs a unit test can't see: a request
 * actually traveling through the full Spring stack (security filter chain, controller
 * binding, service, and a real Postgres) and coming back with the expected status code.
 *
 * <p>
 * Opt-in by design: it needs a running Postgres, so it is disabled by default and runs
 * only when the app is deployed with the `backend.integration` flag enabled:
 *
 * <pre>
 * mvn test -Dbackend.integration=true -Dspring.datasource.url=jdbc:postgresql://host:5432/appdb
 * </pre>
 *
 * It uses a throwaway schema and cleans up after itself.
 */
@SpringBootTest
@AutoConfigureMockMvc
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class ApiSmokeTest {

	@Autowired
	private MockMvc mockMvc;

	/**
	 * Point the context at a throwaway Postgres: use the given url (or localhost) with a
	 * unique database and a user that can CREATE DATABASE, and let Hibernate create the
	 * schema for the test. The app is normally wired for an existing schema
	 * (ddl-auto=none); this override is what makes the test self-contained.
	 */
	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "api_smoke_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the smoke test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
		// Seeding is off by default (D25); this suite logs in as a seeded account, so opt
		// in.
		registry.add("app.seed.enabled", () -> "true");
		// Isolate upload storage in a throwaway temp dir: the startup orphan-file cleanup
		// sees an empty DB, so against the real backend/uploads/ it would delete real
		// files.
		String uploadDir;
		try {
			uploadDir = java.nio.file.Files.createTempDirectory("api_smoke_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir for the smoke test", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	/** Log in as a seeded admin and return a JWT bearer token. */
	private String login(String username, String password) throws Exception {
		String body = "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
		String responseBody = mockMvc.perform(post("/api/auth/login").contentType("application/json").content(body))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		com.fasterxml.jackson.databind.JsonNode node = new com.fasterxml.jackson.databind.ObjectMapper()
			.readTree(responseBody);
		String token = node.path("token").asText(null);
		if (token == null || token.isBlank()) {
			throw new IllegalStateException("Expected a token in the login response body");
		}
		return token;
	}

	/**
	 * GET /users with a valid token returns 200.
	 */
	@Test
	void userListReturns200() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		mockMvc.perform(get("/api/user").header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk());
	}

	/**
	 * GET /search?q=... returns 200 (cross-domain content search).
	 */
	@Test
	void searchReturns200() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		mockMvc.perform(get("/api/search").param("q", "a").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk());
	}

	// --- Error responses -------------------------------------------------------------

	/**
	 * An unauthenticated request is rejected with 401 (not a 500).
	 */
	@Test
	void unauthenticatedReturns401() throws Exception {
		mockMvc.perform(get("/api/user")).andExpect(status().isUnauthorized());
	}

	// --- Class-table inheritance (Post base / Errand / Occasion subtypes) -------------

	/**
	 * Fetch the id of the first seeded subject — a valid FK target for the CTI
	 * round-trips.
	 */
	private String firstSubjectId(String bearer) throws Exception {
		String body = mockMvc.perform(get("/api/subject").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		com.fasterxml.jackson.databind.JsonNode arr = new com.fasterxml.jackson.databind.ObjectMapper().readTree(body);
		if (arr == null || !arr.isArray() || arr.isEmpty()) {
			throw new IllegalStateException("Expected at least one seeded subject");
		}
		return arr.get(0).get("id").asText();
	}

	/**
	 * A plain post round-trips through the base table, keeping its title and markdown
	 * content.
	 */
	@Test
	void postRoundTrips() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		String subjectId = firstSubjectId(bearer);
		String body = "{\"title\":\"CTI post\",\"content\":\"hello base\",\"subjectId\":\"" + subjectId + "\"}";
		String created = mockMvc
			.perform(post("/api/post").contentType("application/json")
				.content(body)
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().is2xxSuccessful())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(created).get("id").asText();
		mockMvc.perform(get("/api/post/" + id).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("CTI post"))
			.andExpect(jsonPath("$.content").value("hello base"));
	}

	/**
	 * An occasion round-trips and returns its inherited base fields (title, markdown
	 * description) alongside its subtype fields — proving the JOINED base row is read
	 * back through the subtype.
	 */
	@Test
	void occasionRoundTripsWithInheritedBaseFields() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		String subjectId = firstSubjectId(bearer);
		String body = "{\"title\":\"CTI occasion\",\"description\":\"inherited base field\",\"startAt\":\"2026-03-01T10:00:00Z\","
				+ "\"endAt\":\"2026-03-01T11:00:00Z\",\"color\":\"#ff0000\",\"location\":\"lab\",\"subjectId\":\""
				+ subjectId + "\"}";
		String created = mockMvc
			.perform(post("/api/occasion").contentType("application/json")
				.content(body)
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().is2xxSuccessful())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String id = new com.fasterxml.jackson.databind.ObjectMapper().readTree(created).get("id").asText();
		mockMvc.perform(get("/api/occasion/" + id).header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.title").value("CTI occasion"))
			.andExpect(jsonPath("$.description").value("inherited base field"))
			.andExpect(jsonPath("$.startAt").isNotEmpty());
	}

	/**
	 * An occasion's base row must NOT leak into the plain-post list — the staff-only
	 * subtypes are scoped out of the public post surface by the exact-Post guard in
	 * PostService.
	 */
	@Test
	void postListExcludesOccasions() throws Exception {
		String bearer = "Bearer " + login("alice", "111111");
		String subjectId = firstSubjectId(bearer);
		String occBody = "{\"title\":\"Hidden from posts\",\"startAt\":\"2026-03-02T10:00:00Z\",\"endAt\":\"2026-03-02T11:00:00Z\","
				+ "\"color\":\"#00ff00\",\"subjectId\":\"" + subjectId + "\"}";
		String created = mockMvc
			.perform(post("/api/occasion").contentType("application/json")
				.content(occBody)
				.header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().is2xxSuccessful())
			.andReturn()
			.getResponse()
			.getContentAsString();
		String occId = new com.fasterxml.jackson.databind.ObjectMapper().readTree(created).get("id").asText();
		String list = mockMvc.perform(get("/api/post").header(HttpHeaders.AUTHORIZATION, bearer))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		com.fasterxml.jackson.databind.JsonNode listNode = new com.fasterxml.jackson.databind.ObjectMapper()
			.readTree(list);
		// The post list is paged ({items, page, ...}) — the items live under "items".
		com.fasterxml.jackson.databind.JsonNode items = listNode.isArray() ? listNode : listNode.get("items");
		for (int i = 0; i < items.size(); i++) {
			org.junit.jupiter.api.Assertions.assertNotEquals(occId, items.get(i).get("id").asText(),
					"an occasion's base row must not leak into the plain-post list");
		}
	}

}

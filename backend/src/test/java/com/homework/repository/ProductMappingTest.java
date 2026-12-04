package com.homework.repository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Product;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.homework.config.JpaConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * The {@link Product} entity round-trips through a real Postgres: the reserved-word
 * {@code references} column is quoted correctly by the mapping, the JSONB sections
 * round-trip as strings, the UUID id is app-generated, and the audit columns are filled.
 *
 * <p>
 * A JPA slice (no runners/seeders) pointed at a throwaway database — the same opt-in
 * convention as {@code ApiSmokeTest} (needs a running Postgres):
 *
 * <pre>
 * mvn test -Dtest=ProductMappingTest -Dbackend.integration=true
 * </pre>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class ProductMappingTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	@Autowired
	private ProductRepository productRepository;

	/**
	 * Point the context at a throwaway Postgres (unique database) and let Hibernate
	 * generate the schema — booting the context alone proves the {@code [references]}
	 * column name survives DDL generation against a reserved keyword.
	 */
	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "product_map_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the product mapping test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
		// Isolate upload storage in a throwaway temp dir (see ApiSmokeTest).
		String uploadDir;
		try {
			uploadDir = java.nio.file.Files.createTempDirectory("product_map_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir for the product mapping test", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	/**
	 * A full product row (all JSONB sections filled, including the reserved-word
	 * {@code references} column) is saved, read back, and comes back unchanged.
	 */
	@Test
	void productRoundTripsIncludingQuotedReferencesColumn() throws Exception {
		Product p = new Product();
		p.setKinds("[\"post\"]");
		p.setName("A title");
		p.setBody("the body");
		p.setAuthors("[1]");
		p.setSubjects("[2]");
		p.setReferences("{\"media\":[7]}");
		p.setSpecs("{}");

		Product saved = productRepository.saveAndFlush(p);
		assertNotNull(saved.getId(), "the uuid id should be app-generated on save");

		Product back = productRepository.findById(saved.getId()).orElseThrow();
		assertEquals(MAPPER.readTree(p.getKinds()), MAPPER.readTree(back.getKinds()));
		assertEquals(p.getName(), back.getName());
		assertEquals(p.getBody(), back.getBody());
		assertEquals(MAPPER.readTree(p.getAuthors()), MAPPER.readTree(back.getAuthors()));
		assertEquals(MAPPER.readTree(p.getSubjects()), MAPPER.readTree(back.getSubjects()));
		assertEquals(MAPPER.readTree(p.getReferences()), MAPPER.readTree(back.getReferences()));
		assertEquals(MAPPER.readTree(p.getSpecs()), MAPPER.readTree(back.getSpecs()));
		assertNotNull(back.getCreated(), "created should be filled by auditing");
		assertNotNull(back.getUpdated(), "updated should be filled by auditing");

		JsonNode refs = MAPPER.readTree(back.getReferences());
		assertEquals(7, refs.get("media").get(0).asInt(), "the reserved-word references column must round-trip");
	}

}

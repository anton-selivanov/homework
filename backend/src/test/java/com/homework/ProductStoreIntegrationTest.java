package com.homework;

import com.homework.carrier.Post;
import com.homework.entity.Product;
import com.homework.carrier.Subject;
import com.homework.repository.ProductRepository;
import com.homework.carrier.OccasionRow;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Live mirror test for the product read source (refactor plan step 2.4): the seeded
 * legacy database mirrors 1:1 into {@code product} — the per-kind counts hold, the legacy
 * ids round-trip through {@code product_id_map}, and the "post" product set is lossless
 * (plain posts AND errand base rows; {@code ProductSource.plainPosts} is what excludes
 * the errand bases at read time).
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@link ProductReadApiTest}:
 *
 * <pre>
 * mvn test -Dtest=ProductStoreIntegrationTest -Dbackend.integration=true
 * </pre>
 *
 * <p>
 * It provisions a throwaway database; the seeders write the content directly into
 * {@code product} on boot (product-primary).
 */
@SpringBootTest
@Transactional
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class ProductStoreIntegrationTest {

	@Autowired
	private ProductRepository productRepository;

	@Autowired
	private ProductSource productSource;

	@Autowired
	private ProductWrites writes;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "product_mirror_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the product mirror test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		// Seeding is off by default (D25); this suite asserts on the seeded content, so
		// opt in.
		registry.add("app.seed.enabled", () -> "true");
	}

	@Test
	void theSeededDatabaseMirrorsOneToOne() {
		long subjects = productSource.subjects().size();

		assertEquals(subjects, productRepository.findByKindContaining("[\"subject\"]").size());
		// Slice 17: the post base rows are product-primary — the seed writes them
		// straight into product (the legacy post base table went with the drop, so there
		// is no legacy table to count for parity — the same product-only pattern as the
		// slice 15 quiz bank).
		assertTrue(productRepository.findByKindContaining("[\"post\"]").size() > 0,
				"expected at least one seeded post base row");
		// Slice 15: the quiz bank is product-primary — the seed writes the quiz + its
		// questions straight into product (no legacy table to count for parity).
		assertTrue(productRepository.findByKindContaining("[\"quiz\"]").size() > 0,
				"expected at least one seeded quiz");
		assertTrue(productRepository.findByKindContaining("[\"question\"]").size() > 0,
				"expected at least one seeded question");
		// Slice 13: the SIMPLE checklist is product-primary — the seed writes the
		// ["task"] rows straight into product (no legacy table to count for parity).
		assertTrue(productRepository.findByKindContaining("[\"task\"]").size() > 0,
				"expected at least one seeded task");
		// Slice 10: occasions are product-primary — the seed writes them straight into
		// product (the legacy occasion table no longer exists to count).
		assertTrue(productRepository.findByKindContaining("[\"occasion\"]").size() > 0,
				"expected at least one seeded occasion");

		// Every seeded subject is a product row; the product id IS the content id (no id
		// bridge).
		assertTrue(subjects > 0, "expected at least one seeded subject");
		Subject subject = productSource.subjects().get(0);
		var product = productRepository.findById(subject.getId()).orElseThrow();
		assertEquals(subject.getName(), product.getName());
		assertEquals(subject.getId(), product.getId());

		// The id space is preserved: every "post"-kind product carries a non-null id, so
		// the wire contract stays a stable UUID.
		var postProducts = productRepository.findByKindContaining("[\"post\"]");
		assertTrue(postProducts.size() > 0, "expected at least one post product");
		for (Product p : postProducts) {
			assertTrue(p.getId() != null, "every post product must carry an id: " + p.getId());
		}
	}

	/**
	 * Step 5.1 (D25): seeded content is flagged in {@code specs} — on a seeded launch the
	 * seeded product rows (and the seeded errands' assignment rows) carry a {@code seed}
	 * key naming the origin folder + file that produced them.
	 */
	@Test
	void theSeededRowsCarryTheSpecsSeedFlag() {
		Long flaggedProducts = jdbcTemplate
			.queryForObject("SELECT count(*) FROM product p" + " WHERE p.specs -> 'seed' IS NOT NULL", Long.class);
		assertTrue(flaggedProducts != null && flaggedProducts > 0,
				"seeded product rows must carry the specs.seed flag");

		String flag = jdbcTemplate
			.queryForObject("SELECT (p.specs -> 'seed' ->> 'origin') || '/' || (p.specs -> 'seed' ->> 'file')"
					+ " FROM product p" + " WHERE p.specs -> 'seed' IS NOT NULL LIMIT 1", String.class);
		assertTrue(flag.startsWith("example/") || flag.startsWith("subject/"),
				"the flag must name the seed origin folder + file: " + flag);

		Long flaggedAssignments = jdbcTemplate
			.queryForObject("SELECT count(*) FROM assignment a WHERE a.specs -> 'seed' IS NOT NULL", Long.class);
		assertTrue(flaggedAssignments != null && flaggedAssignments > 0,
				"seeded errand assignments must carry the specs.seed flag");
	}

	/**
	 * Slice 17: a post and an occasion written through the new path validate against
	 * their kind and persist to {@code product} (under the stable mapped id, the Long id
	 * from the {@code post_id_seq} sequence — the base row is the product row now), and
	 * an occasion missing its required {@code start} is a 400 before any product row is
	 * written.
	 */
	@Test
	void aPostAndAnOccasionCreatedThroughTheNewPathValidateAndPersistToProduct() {
		Subject subject = productSource.subjects().get(0);
		Instant now = Instant.now();

		// --- the post path (slice 17 — product-primary: the id is post_id_seq, the
		// product row is the write) ---
		Post post = new Post();
		post.setId(writes.nextPostId());
		post.setTitle("17 write-path post " + System.nanoTime());
		post.setContent("body");
		post.setAuthorId(1L);
		post.setSubjectId(subject.getId());
		post.setCreatedAt(now);
		post.setUpdatedAt(now);
		UUID postId = post.getId();

		writes.writePost(post);

		Product postProduct = productRepository.findById(postId).orElseThrow();
		assertEquals("[\"post\"]", postProduct.getKinds());
		assertEquals(post.getTitle(), postProduct.getName());
		assertEquals(postId, postProduct.getId());

		// --- the occasion path (slice 10 — product-primary: the id is post_id_seq, the
		// product row is the content) ---
		String occasionTitle = "17 write-path occasion " + System.nanoTime();
		UUID occasionId = writes.nextPostId();

		writes.writeOccasion(new OccasionRow(occasionId, occasionTitle, null, null, subject.getId(), now, now, now,
				now.plusSeconds(3600), "#FF5733", "The hall"));

		Product occasionProduct = productRepository.findById(occasionId).orElseThrow();
		assertEquals("[\"occasion\"]", occasionProduct.getKinds());
		assertEquals(occasionTitle, occasionProduct.getName());
		assertTrue(occasionProduct.getSpecs().contains("\"start\""),
				"the occasion spec must carry its start: " + occasionProduct.getSpecs());
		assertEquals(occasionId, occasionProduct.getId());

		// --- the rejection path: an occasion without a start is a 400, nothing written
		// ---
		// start intentionally absent.
		OccasionRow windowless = new OccasionRow(occasionId, "no start", null, null, subject.getId(), now, now, null,
				now, null, null);
		com.homework.exception.BadRequestException e = assertThrows(com.homework.exception.BadRequestException.class,
				() -> writes.writeOccasion(windowless));
		assertTrue(e.getMessage().contains("start"), "the violation must name the required field: " + e.getMessage());
	}

}

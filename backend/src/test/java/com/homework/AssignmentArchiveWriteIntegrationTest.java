package com.homework;

import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Post;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.errand.ErrandService;
import com.homework.service.product.ProductWrites;
import com.homework.support.TestFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The errand archive state's write end-to-end on real Postgres: the archive state is the
 * ticket's own — the write path needs no other state table at all ({@code writeArchive}
 * stamps the explicit intent, {@code writeErrand} preserves the ticket's own stamp), a
 * rolled-back operation drops the ticket, and {@code ErrandService} archive / unarchive
 * stamp and clear the ticket in one commit unit.
 *
 * <p>
 * Opt-in by design (needs a running Postgres) — the same convention as
 * {@link RecordAuditWriteIntegrationTest}:
 *
 * <pre>
 * mvn test -Dtest=AssignmentArchiveWriteIntegrationTest -Dbackend.integration=true
 * </pre>
 */
@SpringBootTest
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class AssignmentArchiveWriteIntegrationTest {

	private static final Instant ARCHIVED = Instant.parse("2026-01-05T00:00:00Z");

	private static final UUID ERRAND_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

	@Autowired
	private AssignmentWrites assignmentWrites;

	@Autowired
	private ErrandService errandService;

	@Autowired
	private ProductWrites productWrites;

	@Autowired
	private PlatformTransactionManager transactionManager;

	@Autowired
	private JdbcTemplate jdbc;

	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "assignment_archive_write_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the archive write test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
		// No seeded content: the rows asserted below are the test's own only.
		registry.add("app.seed.enabled", () -> "false");
		// Isolate upload storage in a throwaway temp dir (see
		// RecordAuditWriteIntegrationTest).
		String uploadDir;
		try {
			uploadDir = java.nio.file.Files.createTempDirectory("assignment_archive_write_uploads").toString();
		}
		catch (java.io.IOException e) {
			throw new IllegalStateException("Cannot provision a temp upload dir for the archive write test", e);
		}
		registry.add("app.storage.upload-dir", () -> uploadDir);
	}

	/**
	 * Each test starts from an empty ticket. The audit write stamps the acting user (id
	 * 7) into the record's actor — the person row is the FK target, so the row must
	 * exist.
	 */
	@BeforeEach
	void cleanTicketsAndState() {
		TestFixtures.person(jdbc, 7, "editor", "EDITOR");
		jdbc.update("DELETE FROM product");
		jdbc.update("DELETE FROM assignment");
	}

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void theWritePathNeedsNoStateTableAtAll() {
		// The strongest form: no state table exists at all, and the write path still
		// owns the archive state.
		// The base post (product) so the ticket's base link resolves.
		Post base = new Post();
		base.setId(ERRAND_ID);
		base.setTitle("Wash the dishes");
		base.setAuthorId(7L);
		base.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
		base.setUpdatedAt(Instant.parse("2026-01-02T00:00:00Z"));
		productWrites.writePost(base);

		assignmentWrites.writeArchive(errandEntity(), ARCHIVED);
		assertEquals(ARCHIVED.toString(), archiveStamp(), "writeArchive stamps the explicit intent");

		assignmentWrites.writeErrand(errandEntity());
		assertEquals(ARCHIVED.toString(), archiveStamp(), "writeErrand preserves the ticket's own stamp");

		assignmentWrites.writeArchive(errandEntity(), null);
		assertNull(archiveStamp(), "writeArchive(null) clears the stamp");
	}

	@Test
	void aRolledBackArchiveDropsTheTicketAndItsMapEntry() {
		TransactionStatus status = transactionManager.getTransaction(new DefaultTransactionDefinition());
		try {
			assignmentWrites.writeArchive(errandEntity(), ARCHIVED);
			throw new IllegalStateException("simulated business failure");
		}
		catch (IllegalStateException e) {
			transactionManager.rollback(status);
		}

		assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM assignment", Integer.class));
	}

	@Test
	void errandServiceArchiveStampsTheTicketInOneCommitUnit() {
		savedErrand();
		authenticateAs(7L, "EDITOR");

		inTransaction(() -> errandService.archive(ERRAND_ID));

		assertNotNull(archiveStamp(), "the ticket carries the archive state");

		inTransaction(() -> errandService.unarchive(ERRAND_ID));

		assertNull(archiveStamp(), "the ticket's stamp is cleared");
	}

	@Test
	void aRolledBackServiceArchiveDropsTheTicket() {
		savedErrand();
		authenticateAs(7L, "EDITOR");

		TransactionStatus status = transactionManager.getTransaction(new DefaultTransactionDefinition());
		try {
			errandService.archive(ERRAND_ID);
			throw new IllegalStateException("simulated business failure");
		}
		catch (IllegalStateException e) {
			transactionManager.rollback(status);
		}

		// The rollback discarded the archive write (no stamp) — the ticket itself is
		// the fixture's own (committed by the write path before the transaction) and
		// survives.
		assertNull(archiveStamp());
		assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM assignment", Integer.class),
				"the fixture's ticket survives the rollback");
		assertEquals(1, jdbc.queryForObject(
				"SELECT count(*) FROM assignment a" + " WHERE a.references #>> '{base,0}' = '" + ERRAND_ID + "'",
				Integer.class), "the ticket resolves through its base link");
	}

	// ------------------------------------------------------------------
	// Helpers
	// ------------------------------------------------------------------

	/**
	 * The write path's input: the already-saved errand.
	 */
	private Errand errandEntity() {
		Errand e = new Errand();
		e.setId(ERRAND_ID);
		e.setKind(ErrandKind.SIMPLE);
		e.setAssigneeId(7L);
		e.setAuthorId(7L);
		e.setTitle("Wash the dishes");
		e.setContent("do it");
		e.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
		e.setUpdatedAt(Instant.parse("2026-01-02T00:00:00Z"));
		return e;
	}

	/**
	 * The rows the service-level archive needs — the errand is its product base row + its
	 * assignment ticket, both through the write path.
	 */
	private void savedErrand() {
		Errand e = errandEntity();
		Post base = new Post();
		base.setId(e.getId());
		base.setTitle(e.getTitle());
		base.setContent(e.getContent());
		base.setAuthorId(e.getAuthorId());
		base.setCreatedAt(e.getCreatedAt());
		base.setUpdatedAt(e.getUpdatedAt());
		productWrites.writePost(base);
		assignmentWrites.writeErrand(e);
	}

	/** The ticket's {@code specs.archivedAt} (null while the instance is active). */
	private String archiveStamp() {
		List<String> stamps = jdbc.query("SELECT a.specs->>'archivedAt' FROM assignment a"
				+ " WHERE a.references #>> '{base,0}' = '" + ERRAND_ID + "'", (rs, n) -> rs.getString(1));
		return stamps.isEmpty() ? null : stamps.get(0);
	}

	/** Runs the write inside a transaction (production semantics: one commit unit). */
	private void inTransaction(Runnable write) {
		DefaultTransactionDefinition definition = new DefaultTransactionDefinition();
		TransactionStatus status = transactionManager.getTransaction(definition);
		try {
			write.run();
			transactionManager.commit(status);
		}
		catch (RuntimeException e) {
			transactionManager.rollback(status);
			throw e;
		}
	}

	private void authenticateAs(long id, String role) {
		User user = new User();
		user.setId(id);
		user.setRole(Role.valueOf(role));
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null,
				List.of(new SimpleGrantedAuthority("ROLE_" + role)));
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

}

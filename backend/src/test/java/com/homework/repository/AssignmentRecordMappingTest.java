package com.homework.repository;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Assignment;
import com.homework.entity.Person;
import com.homework.entity.Record;
import com.homework.migration.AssignmentTableMigrator;
import com.homework.migration.PersonTableMigrator;
import com.homework.migration.RecordTableMigrator;
import com.homework.migration.SchemaInspector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.homework.config.JpaConfig;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The {@link Assignment} and {@link Record} entities round-trip through a real Postgres:
 * the reserved-word {@code references} column is quoted correctly by the mapping, the
 * JSONB sections round-trip as strings, the UUID ids are app-generated, the typed person
 * edges ({@code assignee} / {@code actor}) are enforced as FKs, and the append-only
 * {@code record} table has no update column (P6).
 *
 * <p>
 * A JPA slice pointed at a throwaway database whose schema is created by the real table
 * migrators (the production DDL) — the same opt-in convention as
 * {@code ProductMappingTest} (needs a running Postgres):
 *
 * <pre>
 * mvn test -Dtest=AssignmentRecordMappingTest -Dbackend.integration=true
 * </pre>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@org.junit.jupiter.api.condition.EnabledIfSystemProperty(named = "backend.integration", matches = "true")
class AssignmentRecordMappingTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	@Autowired
	private PersonRepository personRepository;

	@Autowired
	private AssignmentRepository assignmentRepository;

	@Autowired
	private RecordRepository recordRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	/**
	 * Point the context at a throwaway Postgres (unique database); the schema is created
	 * per test by the production migrators (see {@link #createTables()}) so the entity
	 * mappings are exercised against the exact production DDL.
	 */
	@DynamicPropertySource
	static void postgres(DynamicPropertyRegistry registry) {
		String url = System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/appdb");
		String user = System.getProperty("spring.datasource.username", "postgres");
		String password = System.getProperty("spring.datasource.password", "postgres");
		String dbName = "assignment_record_map_" + System.nanoTime();
		try (java.sql.Connection c = java.sql.DriverManager.getConnection(url, user, password);
				java.sql.Statement s = c.createStatement()) {
			s.executeUpdate("DROP DATABASE IF EXISTS " + dbName);
			s.executeUpdate("CREATE DATABASE " + dbName);
		}
		catch (Exception e) {
			throw new IllegalStateException("Cannot provision Postgres for the assignment/record mapping test", e);
		}
		registry.add("spring.datasource.url", () -> url.replace("/appdb", "/" + dbName));
		registry.add("spring.datasource.username", () -> user);
		registry.add("spring.datasource.password", () -> password);
		// The production DDL comes from the table migrators (typed FKs, event index),
		// not Hibernate — so the entities are mapped against that exact schema.
		registry.add("spring.jpa.hibernate.ddl-auto", () -> "none");
	}

	/**
	 * Create the tables with the real production migrators (the same DDL a fresh database
	 * gets at boot) so the mapping is exercised against the exact schema — including the
	 * typed person FKs and the {@code event} index Hibernate would not generate from the
	 * id-as-data entity fields.
	 */
	@BeforeEach
	void createTables() {
		SchemaInspector schema = new SchemaInspector(jdbcTemplate);
		new PersonTableMigrator(jdbcTemplate, schema).run(null);
		new AssignmentTableMigrator(jdbcTemplate, schema).run(null);
		new RecordTableMigrator(jdbcTemplate, schema).run(null);
	}

	@Test
	void assignmentRoundTripsIncludingQuotedReferencesAndTypedAssignee() throws Exception {
		Person person = new Person();
		person.setName("{\"login\":\"alice\"}");
		person.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"x\"}");
		person.setPermissions("{\"role\":\"editor\"}");
		person = personRepository.saveAndFlush(person);

		Assignment a = new Assignment();
		a.setKinds("[\"habit\"]");
		a.setName("Morning reading");
		a.setAuthors("[" + person.getId() + "]");
		a.setReferences("[\"11111111-1111-1111-1111-111111111111\"]");
		a.setAssignee(person.getId());
		a.setSpecs("{\"due\":\"2026-11-15T09:00:00Z\"}");

		Assignment saved = assignmentRepository.saveAndFlush(a);
		assertNotNull(saved.getId(), "the uuid id should be app-generated on save");

		Assignment back = assignmentRepository.findById(saved.getId()).orElseThrow();
		assertEquals(MAPPER.readTree(a.getKinds()), MAPPER.readTree(back.getKinds()));
		assertEquals(a.getName(), back.getName());
		assertEquals(MAPPER.readTree(a.getAuthors()), MAPPER.readTree(back.getAuthors()));
		assertEquals(a.getAssignee(), back.getAssignee());
		assertEquals(MAPPER.readTree(a.getReferences()), MAPPER.readTree(back.getReferences()));
		assertEquals(MAPPER.readTree(a.getSpecs()), MAPPER.readTree(back.getSpecs()));
		assertNotNull(back.getCreated(), "created should be filled by auditing");
		assertNotNull(back.getUpdated(), "updated should be filled by auditing");

		JsonNode refs = MAPPER.readTree(back.getReferences());
		assertTrue(refs.isArray() && refs.get(0).asText().startsWith("11111111"),
				"the reserved-word references column must round-trip");

		// The typed person edge is a real FK, not just data.
		assertTrue(fkExists("assignment", "person"), "assignment.assignee must be an FK to person");
	}

	@Test
	void recordRoundTripsAppendOnlyWithNullableTypedActor() throws Exception {
		Person person = new Person();
		person.setName("{\"login\":\"bob\"}");
		person.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"x\"}");
		person.setPermissions("{\"role\":\"editor\"}");
		person = personRepository.saveAndFlush(person);

		Instant occurred = Instant.parse("2026-11-14T16:00:00Z");
		Record r = new Record();
		r.setEvent("score");
		r.setActor(person.getId());
		r.setDetails(
				"{\"points\":4,\"total\":5,\"assignmentId\":\"22222222-2222-2222-2222-222222222222\",\"productId\":\"33333333-3333-3333-3333-333333333333\"}");
		r.setOccurred(occurred);

		Record saved = recordRepository.saveAndFlush(r);
		assertNotNull(saved.getId(), "the uuid id should be app-generated on save");

		Record back = recordRepository.findById(saved.getId()).orElseThrow();
		assertEquals(r.getEvent(), back.getEvent());
		assertEquals(r.getActor(), back.getActor());
		assertEquals(MAPPER.readTree(r.getDetails()), MAPPER.readTree(back.getDetails()));
		assertEquals(occurred, back.getOccurred(), "occurred must round-trip untouched");

		// System events: the typed actor edge is nullable.
		Record system = new Record();
		system.setEvent("state");
		system.setDetails("{\"from\":\"open\",\"to\":\"closed\"}");
		system.setOccurred(Instant.parse("2026-11-15T08:00:00Z"));
		Record savedSystem = recordRepository.saveAndFlush(system);
		assertNull(recordRepository.findById(savedSystem.getId()).orElseThrow().getActor(),
				"a system record must have a null actor");

		// Append-only (P6): no update column; the event index and actor FK are present.
		assertFalse(recordHasColumn("updated"), "record must have no updated column (append-only)");
		assertTrue(indexExists("idx_record_event"), "record must carry the event index");
		assertTrue(fkExists("record", "person"), "record.actor must be an FK to person");
	}

	private boolean recordHasColumn(String column) {
		Boolean exists = jdbcTemplate.queryForObject(
				"SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_name = ? AND column_name = ?)",
				Boolean.class, "record", column);
		return Boolean.TRUE.equals(exists);
	}

	private boolean indexExists(String index) {
		Boolean exists = jdbcTemplate.queryForObject(
				"SELECT EXISTS(SELECT 1 FROM pg_indexes WHERE tablename = 'record' AND indexname = ?)", Boolean.class,
				index);
		return Boolean.TRUE.equals(exists);
	}

	private boolean fkExists(String table, String referenced) {
		Boolean exists = jdbcTemplate
			.queryForObject("SELECT EXISTS(SELECT 1 FROM information_schema.table_constraints tc "
					+ "JOIN information_schema.referential_constraints rc ON rc.constraint_name = tc.constraint_name "
					+ "WHERE tc.table_name = ? AND tc.constraint_type = 'FOREIGN KEY' "
					+ "AND rc.unique_constraint_name IN (SELECT kcu.constraint_name FROM information_schema.table_constraints kcu WHERE kcu.table_name = ? AND kcu.constraint_type = 'PRIMARY KEY'))",
					Boolean.class, table, referenced);
		return Boolean.TRUE.equals(exists);
	}

}

package com.homework.service.assignment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.util.InstantDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The re-pointed errand write path (refactor plan step 6.1): a no-op when the errand has
 * no assignee; otherwise a kind-mapped upsert of the ticket under the stable assignment
 * id (the owner in {@code authors}, the doer on the typed edge, the base/quiz product
 * links by identity — the legacy ids ARE the product UUIDs), plus the delete that removes
 * the ticket. The row shape is owned here and shared with the read-time mirror, so the
 * two cannot drift.
 *
 * <p>
 * The archive state (step 6.1, slice 6): the write path never reads the legacy
 * {@code progress} row for it — {@code writeErrand} preserves the stamp the ticket
 * already carries (a fresh ticket stamps none), {@code writeArchive} takes it as the
 * caller's explicit intent, and only the mirror's upsert still derives it from the legacy
 * row (the legacy-state view that goes with the table in the final slice).
 */
class AssignmentWritesTest {

	private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");

	private static final Instant UPDATED = Instant.parse("2026-01-02T00:00:00Z");

	private static final Instant ARCHIVED = Instant.parse("2026-01-05T00:00:00Z");

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final ObjectMapper mapper = newMapper();

	private final AssignmentWrites writes = new AssignmentWrites(jdbcTemplate, mapper);

	private final UUID errandId = UUID.randomUUID();

	private final UUID quizId = UUID.randomUUID();

	private static ObjectMapper newMapper() {
		ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
		mapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		SimpleModule module = new SimpleModule("InstantModule");
		module.addDeserializer(Instant.class, new InstantDeserializer());
		mapper.registerModule(module);
		return mapper;
	}

	private Errand errand(UUID id, ErrandKind kind, Long assignee, Long author) {
		Errand e = new Errand();
		e.setId(id);
		e.setKind(kind);
		e.setAssigneeId(assignee);
		e.setAuthorId(author);
		e.setTitle("A title");
		e.setCreatedAt(CREATED);
		e.setUpdatedAt(UPDATED);
		return e;
	}

	@Test
	void skipsErrandsWithoutAnAssignee() {
		writes.writeErrand(errand(errandId, ErrandKind.SIMPLE, null, 5L));

		// The null-assignee check short-circuits before any table is touched (assignee is
		// NOT NULL — the same rule the read-time mirror enforces).
		verifyNoInteractions(jdbcTemplate);
	}

	@Test
	void upsertsTheTicketUnderTheStableMappedId() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("SELECT a.id FROM assignment a"), any(RowMapper.class),
				eq(errandId.toString())))
			.thenReturn(List.of(assignment));

		writes.writeErrand(errand(errandId, ErrandKind.SIMPLE, 9L, 5L));

		// A fresh ticket carries no archive stamp (its own specs are empty) — the write
		// path never reads the legacy progress row for it (slice 6).
		verify(jdbcTemplate).update(contains("INSERT INTO assignment"), eq(assignment), eq("[\"task-do\"]"),
				eq("A title"), eq("[5]"), eq("{\"base\":[\"" + errandId + "\"]}"), eq(9L), eq("{}"),
				eq(java.sql.Timestamp.from(CREATED)), eq(java.sql.Timestamp.from(UPDATED)));
		verify(jdbcTemplate, never()).query(contains("FROM progress"), any(RowMapper.class), anyLong());
	}

	@Test
	void writeErrandPreservesTheTicketOwnArchiveStamp() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("SELECT a.id FROM assignment a"), any(RowMapper.class),
				eq(errandId.toString())))
			.thenReturn(List.of(assignment));
		when(jdbcTemplate.query(contains("a.specs->>'archivedAt'"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of(ARCHIVED));

		writes.writeErrand(errand(errandId, ErrandKind.HABIT, 7L, 5L));

		// The stamp is preserved from the ticket's own specs (self-consistent) — the
		// write path never reads the legacy progress row for it (slice 6).
		verify(jdbcTemplate).update(contains("INSERT INTO assignment"), eq(assignment), eq("[\"habit\"]"),
				eq("A title"), eq("[5]"), eq("{\"base\":[\"" + errandId + "\"]}"), eq(7L),
				argThat((String s) -> s.contains("\"archivedAt\":\"" + ARCHIVED + "\"")),
				eq(java.sql.Timestamp.from(CREATED)), eq(java.sql.Timestamp.from(UPDATED)));
		verify(jdbcTemplate, never()).query(contains("FROM progress"), any(RowMapper.class), anyLong());
	}

	@Test
	void writeArchiveStampsTheExplicitArchiveTime() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("SELECT a.id FROM assignment a"), any(RowMapper.class),
				eq(errandId.toString())))
			.thenReturn(List.of(assignment));

		writes.writeArchive(errand(errandId, ErrandKind.SIMPLE, 9L, 5L), ARCHIVED);

		// The stamp is the caller's explicit intent — no progress read, no ticket read.
		verify(jdbcTemplate).update(contains("INSERT INTO assignment"), eq(assignment), any(), any(), any(), any(),
				eq(9L), argThat((String s) -> s.contains("\"archivedAt\":\"" + ARCHIVED + "\"")),
				eq(java.sql.Timestamp.from(CREATED)), eq(java.sql.Timestamp.from(UPDATED)));
		verify(jdbcTemplate, never()).query(contains("FROM progress"), any(RowMapper.class), anyLong());
	}

	@Test
	void writeArchiveWithAClearedStateStampsNoArchiveTime() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("SELECT a.id FROM assignment a"), any(RowMapper.class),
				eq(errandId.toString())))
			.thenReturn(List.of(assignment));

		writes.writeArchive(errand(errandId, ErrandKind.SIMPLE, 9L, 5L), null);

		verify(jdbcTemplate).update(contains("INSERT INTO assignment"), eq(assignment), any(), any(), any(), any(),
				eq(9L), eq("{}"), eq(java.sql.Timestamp.from(CREATED)), eq(java.sql.Timestamp.from(UPDATED)));
		verify(jdbcTemplate, never()).query(contains("FROM progress"), any(RowMapper.class), anyLong());
	}

	@Test
	void theMirrorUpsertDerivesTheArchiveStateFromTheTicket() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("SELECT a.id FROM assignment a"), any(RowMapper.class),
				eq(errandId.toString())))
			.thenReturn(List.of(assignment));
		when(jdbcTemplate.query(contains("a.specs->>'archivedAt'"), any(RowMapper.class), eq(errandId.toString())))
			.thenReturn(List.of(ARCHIVED));

		writes.upsertRow(new AssignmentWrites.ErrandUpsert(errandId, "HABIT", 7L, null, false, null, false, null,
				"A title", 5L, CREATED, UPDATED));

		// The archive state is the ticket's own specs.archivedAt (the read path reads
		// its own table, never the legacy progress row).
		verify(jdbcTemplate).update(contains("INSERT INTO assignment"), eq(assignment), eq("[\"habit\"]"), any(), any(),
				any(), eq(7L), argThat((String s) -> s.contains("\"archivedAt\":\"" + ARCHIVED + "\"")), any(), any());
	}

	@Test
	void aQuizTicketCarriesItsBaseAndQuizLinksInTheReferences() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("SELECT a.id FROM assignment a"), any(RowMapper.class),
				eq(errandId.toString())))
			.thenReturn(List.of(assignment));

		Errand e = errand(errandId, ErrandKind.QUIZ, 9L, 5L);
		e.setQuizId(quizId);
		writes.writeErrand(e);

		// The references is the object shape: { base: [baseProduct], quiz: [quizProduct]
		// }.
		verify(jdbcTemplate).update(contains("INSERT INTO assignment"), eq(assignment), eq("[\"quiz-take\"]"), any(),
				any(), argThat((String r) -> r.contains("\"base\":[\"" + errandId + "\"]")
						&& r.contains("\"quiz\":[\"" + quizId + "\"]")),
				any(), any(), any(), any());
	}

	@Test
	void removeErrandDeletesTheTicketRow() {
		UUID assignment = UUID.randomUUID();
		when(jdbcTemplate.query(contains("SELECT a.id FROM assignment a"), any(RowMapper.class),
				eq(errandId.toString())))
			.thenReturn(List.of(assignment));

		writes.removeErrand(errandId);

		verify(jdbcTemplate).update(contains("DELETE FROM assignment WHERE id"), eq(assignment));
	}

	@Test
	void removeErrandIsANoOpWhenUnmapped() {
		when(jdbcTemplate.query(contains("SELECT a.id FROM assignment a"), any(RowMapper.class),
				eq(errandId.toString())))
			.thenReturn(List.of());

		writes.removeErrand(errandId);

		// The base link resolved to no ticket — the lookup ran, but no row was removed.
		verify(jdbcTemplate, never()).update(contains("DELETE FROM assignment WHERE id"), any(UUID.class));
	}

}

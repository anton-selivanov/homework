package com.homework.migration;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Record table creation: a no-op when the table already exists; on a fresh database the
 * table DDL is created with the immutable shape — required {@code event} (indexed),
 * nullable typed {@code actor} edge (FK to {@code person(id)}), and no {@code updated}
 * column (append-only, P6).
 */
class RecordTableMigratorTest {

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final SchemaInspector schema = mock(SchemaInspector.class);

	private final RecordTableMigrator migrator = new RecordTableMigrator(jdbcTemplate, schema);

	@Test
	void alreadyExistsIsSkipped() {
		when(schema.tableExists("record")).thenReturn(true);

		migrator.run(null);

		verifyNoInteractions(jdbcTemplate);
	}

	@Test
	void createsImmutableTableWithTypedActorEdgeAndEventIndex() {
		when(schema.tableExists("record")).thenReturn(false);

		migrator.run(null);

		verify(jdbcTemplate).update(contains("CREATE TABLE public.record"));
		verify(jdbcTemplate).update(contains("event TEXT NOT NULL"));
		verify(jdbcTemplate).update(contains("actor BIGINT REFERENCES person(id)"));
		verify(jdbcTemplate).update(contains("occurred TIMESTAMPTZ NOT NULL"));
		verify(jdbcTemplate).update(contains("CREATE INDEX idx_record_event ON record (event)"));
	}

}

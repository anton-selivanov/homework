package com.homework.migration;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Assignment table creation: a no-op when the table already exists; on a fresh database
 * the table DDL is created with the two required JSONB columns NOT NULL, the
 * reserved-word {@code references} column quoted, and the typed {@code assignee} edge as
 * an FK to {@code person(id)}.
 */
class AssignmentTableMigratorTest {

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final SchemaInspector schema = mock(SchemaInspector.class);

	private final AssignmentTableMigrator migrator = new AssignmentTableMigrator(jdbcTemplate, schema);

	@Test
	void alreadyExistsIsSkipped() {
		when(schema.tableExists("assignment")).thenReturn(true);

		migrator.run(null);

		verifyNoInteractions(jdbcTemplate);
	}

	@Test
	void createsTableWithRequiredColumnsAndTypedAssigneeEdge() {
		when(schema.tableExists("assignment")).thenReturn(false);

		migrator.run(null);

		verify(jdbcTemplate).update(contains("CREATE TABLE public.assignment"));
		verify(jdbcTemplate).update(contains("kinds JSONB NOT NULL"));
		verify(jdbcTemplate).update(contains("authors JSONB NOT NULL"));
		verify(jdbcTemplate).update(contains("\"references\" JSONB"));
		verify(jdbcTemplate).update(contains("assignee BIGINT NOT NULL REFERENCES person(id)"));
		verify(jdbcTemplate).update(contains("created TIMESTAMPTZ NOT NULL DEFAULT now()"));
	}

}

package com.homework.migration;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Person table creation: a no-op when the table is up to date; an existing table
 * predating the {@code contacts} column is extended in place; on a fresh database the
 * table DDL (including {@code contacts}) and the login expression index are both created.
 */
class PersonTableMigratorTest {

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final SchemaInspector schema = mock(SchemaInspector.class);

	private final PersonTableMigrator migrator = new PersonTableMigrator(jdbcTemplate, schema);

	@Test
	void alreadyUpToDateIsSkipped() {
		when(schema.tableExists("person")).thenReturn(true);
		when(schema.columnExists("person", "contacts")).thenReturn(true);

		migrator.run(null);

		verifyNoInteractions(jdbcTemplate);
	}

	@Test
	void existingTableWithoutContactsGetsTheColumn() {
		when(schema.tableExists("person")).thenReturn(true);
		when(schema.columnExists("person", "contacts")).thenReturn(false);

		migrator.run(null);

		verify(jdbcTemplate).update(contains("ADD COLUMN contacts JSONB"));
		verifyNoMoreInteractions(jdbcTemplate);
	}

	@Test
	void createsTableWithContactsAndIndex() {
		when(schema.tableExists("person")).thenReturn(false);

		migrator.run(null);

		verify(jdbcTemplate).update(contains("CREATE TABLE public.person"));
		verify(jdbcTemplate).update(contains("contacts JSONB"));
		verify(jdbcTemplate).update(contains("idx_person_login"));
	}

}

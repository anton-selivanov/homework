package com.homework.migration;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Product table creation: a no-op when the table already exists; on a fresh database the
 * table DDL is created with the three required list columns NOT NULL and the
 * reserved-word {@code references} column quoted.
 */
class ProductTableMigratorTest {

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final SchemaInspector schema = mock(SchemaInspector.class);

	private final ProductTableMigrator migrator = new ProductTableMigrator(jdbcTemplate, schema);

	@Test
	void alreadyExistsIsSkipped() {
		when(schema.tableExists("product")).thenReturn(true);

		migrator.run(null);

		verifyNoInteractions(jdbcTemplate);
	}

	@Test
	void createsTableWithRequiredColumnsAndQuotedReferences() {
		when(schema.tableExists("product")).thenReturn(false);

		migrator.run(null);

		verify(jdbcTemplate).update(contains("CREATE TABLE public.product"));
		verify(jdbcTemplate).update(contains("kinds JSONB NOT NULL"));
		verify(jdbcTemplate).update(contains("authors JSONB NOT NULL"));
		verify(jdbcTemplate).update(contains("subjects JSONB NOT NULL"));
		verify(jdbcTemplate).update(contains("\"references\" JSONB"));
		verify(jdbcTemplate).update(contains("created TIMESTAMPTZ NOT NULL DEFAULT now()"));
	}

}

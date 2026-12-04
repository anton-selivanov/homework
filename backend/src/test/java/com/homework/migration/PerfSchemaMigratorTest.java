package com.homework.migration;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.contains;

/**
 * The step 4.2 perf objects (in {@code public}): the {@code perf_product_by_subject} GIN
 * (only where {@code product} exists), and the {@code assignment.perf_due} generated
 * column + {@code perf_assignment_due} b-tree (only where {@code assignment} exists) —
 * each a no-op when already in place.
 */
class PerfSchemaMigratorTest {

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final SchemaInspector schema = mock(SchemaInspector.class);

	private final PerfSchemaMigrator migrator = new PerfSchemaMigrator(jdbcTemplate, schema);

	@Test
	void createsSchemaAndBothIndexSetsOnAFreshFiveTableDatabase() {
		when(schema.tableExists("product")).thenReturn(true);
		when(schema.tableExists("assignment")).thenReturn(true);
		when(schema.columnExists("assignment", "perf_due")).thenReturn(false);

		migrator.run(null);

		verify(jdbcTemplate).update(contains("perf_product_by_subject ON product USING gin (subjects)"));
		verify(jdbcTemplate).update(contains("CREATE OR REPLACE FUNCTION public.perf_spec_due(specs jsonb)"));
		verify(jdbcTemplate).update(contains("ADD COLUMN perf_due TIMESTAMPTZ"));
		verify(jdbcTemplate).update(contains("GENERATED ALWAYS AS (perf_spec_due(specs)) STORED"));
		verify(jdbcTemplate).update(contains("perf_assignment_due ON assignment (perf_due)"));
		verifyNoMoreInteractions(jdbcTemplate);
	}

	@Test
	void isIdempotentWhenEverythingIsAlreadyInPlace() {
		when(schema.tableExists("product")).thenReturn(true);
		when(schema.tableExists("assignment")).thenReturn(true);
		when(schema.columnExists("assignment", "perf_due")).thenReturn(true);

		migrator.run(null);

		// Only the idempotent statements run — the CREATE ... IF NOT EXISTS / OR
		// REPLACE forms; no schema DDL, no column DDL.
		verify(jdbcTemplate).update(contains("perf_product_by_subject"));
		verify(jdbcTemplate).update(contains("CREATE OR REPLACE FUNCTION public.perf_spec_due"));
		verify(jdbcTemplate).update(contains("perf_assignment_due"));
		verifyNoMoreInteractions(jdbcTemplate);
	}

	@Test
	void skipsThePerfObjectsOfAbsentTables() {
		when(schema.tableExists("product")).thenReturn(false);
		when(schema.tableExists("assignment")).thenReturn(false);

		migrator.run(null);

		verifyNoMoreInteractions(jdbcTemplate);
	}

	@Test
	void addsTheGeneratedColumnButKeepsExistingIndexesUntouched() {
		when(schema.tableExists("product")).thenReturn(false);
		when(schema.tableExists("assignment")).thenReturn(true);
		when(schema.columnExists("assignment", "perf_due")).thenReturn(false);

		migrator.run(null);

		verify(jdbcTemplate).update(contains("CREATE OR REPLACE FUNCTION public.perf_spec_due(specs jsonb)"));
		verify(jdbcTemplate).update(contains("ADD COLUMN perf_due TIMESTAMPTZ"));
		verify(jdbcTemplate).update(contains("perf_assignment_due ON assignment (perf_due)"));
		verifyNoMoreInteractions(jdbcTemplate);
	}

}

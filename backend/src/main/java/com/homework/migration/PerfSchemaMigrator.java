package com.homework.migration;

import com.homework.StartupOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * The performance-only (technical) objects of the 5-table model
 * ({@code docs/DATA_MODEL.md} §4.6, D7/D31): they make the two proven-hot queries index
 * scans instead of full table scans, and they change nothing about what a row *means* —
 * the data stays in the primary tables' JSONB sections.
 *
 * <p>
 * Created (idempotently):
 *
 * <ul>
 * <li>the objects live in {@code public} (a Postgres index must be in its table's schema,
 * so there is no separate {@code perf} schema — the {@code perf_} name prefix is the
 * marker for "technical" objects);</li>
 * <li>{@code perf_product_by_subject} — a GIN index on {@code product.subjects}:
 * "everything under subject X" (the core curriculum query, {@code subjects @> '[id]'})
 * becomes a GIN probe;</li>
 * <li>{@code assignment.perf_due} — a <b>generated (stored)</b> column,
 * {@code perf_spec_due(specs)} — a tiny {@code IMMUTABLE} SQL function that extracts
 * {@code (specs ->> 'due')::timestamptz} (the jsonb operators are only {@code STABLE},
 * and a generation expression must be {@code IMMUTABLE}): "what's due this week" is a hot
 * *range* query, and the extraction stays out of the hand-written {@code WHERE} clauses
 * ({@code specs} keeps the data, D7); the column is auto-recalculated on every
 * {@code specs} write, and</li>
 * <li>{@code perf_assignment_due} — the b-tree on it, so the range query is an index
 * scan.</li>
 *
 * <p>
 * The primary tables are created in the model's order ({@code person} → {@code product} →
 * {@code assignment} → {@code record}) before this step runs, so the indexes are built
 * once over current data. A table that is absent is skipped — the objects exist only
 * where their primary table does.
 *
 * <p>
 * <b>Ordering:</b> {@code StartupOrder.PERF_SCHEMA} — after the four table installers.
 *
 * <p>
 * Guarded by {@code app.migration.enabled} (default {@code true}); a no-op when
 * everything is already in place ({@code CREATE ... IF NOT EXISTS} + the
 * {@code SchemaInspector} guards).
 */
@Component
@Order(StartupOrder.PERF_SCHEMA)
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class PerfSchemaMigrator implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(PerfSchemaMigrator.class);

	private final JdbcTemplate jdbcTemplate;

	private final SchemaInspector schema;

	public PerfSchemaMigrator(JdbcTemplate jdbcTemplate, SchemaInspector schema) {
		this.jdbcTemplate = jdbcTemplate;
		this.schema = schema;
	}

	@Override
	public void run(ApplicationArguments args) {
		boolean anything = false;

		if (schema.tableExists("product")) {
			jdbcTemplate.update("CREATE INDEX IF NOT EXISTS perf_product_by_subject ON product USING gin (subjects)");
			anything = true;
		}

		if (schema.tableExists("assignment")) {
			// The jsonb operators are only STABLE, and a generation expression must be
			// IMMUTABLE — so the extraction lives in a tiny immutable function (the
			// standard Postgres pattern for this).
			jdbcTemplate.update("CREATE OR REPLACE FUNCTION public.perf_spec_due(specs jsonb)" + " RETURNS timestamptz"
					+ " LANGUAGE sql IMMUTABLE PARALLEL SAFE" + " AS $$ SELECT ($1 ->> 'due')::timestamptz $$");
			if (!schema.columnExists("assignment", "perf_due")) {
				log.info("Adding the assignment.perf_due generated column ...");
				jdbcTemplate.update("ALTER TABLE assignment ADD COLUMN perf_due TIMESTAMPTZ"
						+ " GENERATED ALWAYS AS (perf_spec_due(specs)) STORED");
			}
			jdbcTemplate.update("CREATE INDEX IF NOT EXISTS perf_assignment_due ON assignment (perf_due)");
			anything = true;
		}

		if (!anything) {
			log.debug("Perf schema already up to date; skipping");
		}
		else {
			log.info("Perf objects in place (perf_product_by_subject, perf_due + perf_assignment_due)");
		}
	}

}

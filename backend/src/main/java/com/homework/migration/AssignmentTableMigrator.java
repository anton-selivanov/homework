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
 * Creates the {@code assignment} table (table 3 in the 5-table model, see
 * {@code docs/DATA_MODEL.md} §4.3) — the ticket (the ball, time-bounded).
 *
 * <p>
 * The table carries: {@code id} (UUID pk), {@code name} (TEXT), {@code kinds} (JSONB
 * list, NOT NULL), {@code authors} (JSONB list, NOT NULL), {@code references} (JSONB: the
 * product(s) it applies to / draws from — a reserved keyword, created with quotes),
 * {@code assignee} (BIGINT NOT NULL FK {@code person(id)} — the one *typed* edge: who the
 * ball is with), {@code specs} (JSONB: {@code due}, {@code recurrence}, …),
 * {@code created} (TIMESTAMPTZ, NOT NULL), {@code updated} (TIMESTAMPTZ).
 *
 * <p>
 * Per D22 the DB is structure only — requiredness (kinds/authors ≥ 1, per-kind
 * {@code name}/{@code due} rules) is enforced by the backend validators, not here. The
 * {@code assignee} FK is the exception: it is the one edge the ball lifecycle must query
 * (person-edges typed, thing-edges data — D9/P6). No other indexes here: the perf objects
 * live in the {@code perf_}-prefixed indexes in {@code public} (see
 * {@code PerfSchemaMigrator}).
 *
 * <p>
 * <b>Ordering:</b> {@code StartupOrder.ASSIGNMENT_TABLE} — after the product step (the
 * tables are created in the model's order: person → product → assignment → record).
 *
 * <p>
 * Guarded by {@code app.migration.enabled} (default {@code true}); a no-op when the table
 * already exists.
 */
@Component
@Order(StartupOrder.ASSIGNMENT_TABLE)
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class AssignmentTableMigrator implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(AssignmentTableMigrator.class);

	private final JdbcTemplate jdbcTemplate;

	private final SchemaInspector schema;

	public AssignmentTableMigrator(JdbcTemplate jdbcTemplate, SchemaInspector schema) {
		this.jdbcTemplate = jdbcTemplate;
		this.schema = schema;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (schema.tableExists("assignment")) {
			log.debug("Assignment table already exists; skipping");
			return;
		}
		log.info("Creating assignment table ...");

		jdbcTemplate.update("CREATE TABLE public.assignment (" + "id UUID PRIMARY KEY," + "name TEXT,"
				+ "kinds JSONB NOT NULL," + "authors JSONB NOT NULL," + "\"references\" JSONB,"
				+ "assignee BIGINT NOT NULL REFERENCES person(id)," + "specs JSONB,"
				+ "created TIMESTAMPTZ NOT NULL DEFAULT now()," + "updated TIMESTAMPTZ" + ")");

		log.info("Assignment table created");
	}

}

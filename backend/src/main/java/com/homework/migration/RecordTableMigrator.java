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
 * Creates the {@code record} table (table 4 in the 5-table model, see
 * {@code docs/DATA_MODEL.md} §4.4) — the autofact (machine-written, immutable).
 *
 * <p>
 * The table carries: {@code id} (UUID pk), {@code event} (TEXT, NOT NULL, indexed — the
 * fact name: score / submission / completion / login / state / …), {@code actor} (BIGINT
 * FK {@code person(id)}, nullable — the one *typed* edge; null for system events),
 * {@code details} (JSONB: the fact itself *and* its references — the assignmentId it
 * discharges, the productId(s) it's about; may copy a product's body for a stable,
 * immutable snapshot), {@code occurred} (TIMESTAMPTZ, NOT NULL — app-set, immutable).
 *
 * <p>
 * <b>Append-only (P6):</b> no {@code updated} column, no update endpoint — corrections
 * are *new* records. All mutable state is derived from records, never stored here.
 *
 * <p>
 * <b>Ordering:</b> {@code StartupOrder.RECORD_TABLE} — after the assignment table (the
 * tables are created in the model's order: person → product → assignment → record).
 *
 * <p>
 * Guarded by {@code app.migration.enabled} (default {@code true}); a no-op when the table
 * already exists.
 */
@Component
@Order(StartupOrder.RECORD_TABLE)
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class RecordTableMigrator implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(RecordTableMigrator.class);

	private final JdbcTemplate jdbcTemplate;

	private final SchemaInspector schema;

	public RecordTableMigrator(JdbcTemplate jdbcTemplate, SchemaInspector schema) {
		this.jdbcTemplate = jdbcTemplate;
		this.schema = schema;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (schema.tableExists("record")) {
			log.debug("Record table already exists; skipping");
			return;
		}
		log.info("Creating record table ...");

		jdbcTemplate.update("CREATE TABLE public.record (" + "id UUID PRIMARY KEY," + "event TEXT NOT NULL,"
				+ "actor BIGINT REFERENCES person(id)," + "details JSONB," + "occurred TIMESTAMPTZ NOT NULL" + ")");

		jdbcTemplate.update("CREATE INDEX idx_record_event ON record (event)");

		log.info("Record table created");
	}

}

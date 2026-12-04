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
 * Creates the {@code product} table (table 2 in the 5-table model, see
 * {@code docs/DATA_MODEL.md} §4.2).
 *
 * <p>
 * The table carries: {@code id} (UUID pk), {@code kinds} (JSONB list, NOT NULL),
 * {@code name} (TEXT), {@code body} (TEXT), {@code authors} (JSONB list, NOT NULL),
 * {@code subjects} (JSONB list, NOT NULL), {@code references} (JSONB: members / links /
 * media — a reserved keyword, created with quotes), {@code specs} (JSONB: the
 * kind-specific flesh, governed by productkinds), {@code created} (TIMESTAMPTZ, NOT
 * NULL), {@code updated} (TIMESTAMPTZ).
 *
 * <p>
 * No indexes here: the GIN/perf objects live in the Phase 4 {@code perf} schema (D31).
 * All the old content tables are untouched — they coexist until Phase 2 re-points
 * reads/writes and Phase 6 drops them.
 *
 * <p>
 * <b>Ordering:</b> {@code StartupOrder.PRODUCT_TABLE} — after the {@code person} steps
 * (person is table 1) and before the legacy schema migrations (it is the next table in
 * the new model).
 *
 * <p>
 * Guarded by {@code app.migration.enabled} (default {@code true}); a no-op when the table
 * already exists.
 */
@Component
@Order(StartupOrder.PRODUCT_TABLE)
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class ProductTableMigrator implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(ProductTableMigrator.class);

	private final JdbcTemplate jdbcTemplate;

	private final SchemaInspector schema;

	public ProductTableMigrator(JdbcTemplate jdbcTemplate, SchemaInspector schema) {
		this.jdbcTemplate = jdbcTemplate;
		this.schema = schema;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (schema.tableExists("product")) {
			log.debug("Product table already exists; skipping");
			return;
		}
		log.info("Creating product table ...");

		jdbcTemplate
			.update("CREATE TABLE public.product (" + "id UUID PRIMARY KEY," + "kinds JSONB NOT NULL," + "name TEXT,"
					+ "body TEXT," + "authors JSONB NOT NULL," + "subjects JSONB NOT NULL," + "\"references\" JSONB,"
					+ "specs JSONB," + "created TIMESTAMPTZ NOT NULL DEFAULT now()," + "updated TIMESTAMPTZ" + ")");

		log.info("Product table created");
	}

}

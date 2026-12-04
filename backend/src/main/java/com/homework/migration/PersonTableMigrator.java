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
 * Creates the {@code person} table (table 1 in the 5-table model, see
 * {@code docs/DATA_MODEL.md} §4.1) and its login expression index.
 *
 * <p>
 * The table carries: {@code name} (JSONB: login / official / nick), {@code password}
 * (JSONB: algorithm, hash, reset token), {@code permissions} (JSONB: role), {@code roles}
 * (JSONB: social/workflow hats), {@code contacts} (JSONB: email / phone),
 * {@code settings} (JSONB), {@code registered} (TIMESTAMPTZ, NOT NULL), {@code updated}
 * (TIMESTAMPTZ).
 *
 * <p>
 * <b>Ordering:</b> {@code StartupOrder.PERSON_TABLE} — the first table in the 5-table
 * model, so it installs before the other tables.
 *
 * <p>
 * Guarded by {@code app.migration.enabled} (default {@code true}); a no-op when the table
 * already exists <i>and</i> is up to date. On an existing table that predates the
 * {@code contacts} column it is added in place ({@code ADD COLUMN IF NOT EXISTS}
 * semantics), so the step stays idempotent.
 */
@Component
@Order(StartupOrder.PERSON_TABLE)
@ConditionalOnProperty(name = "app.migration.enabled", havingValue = "true", matchIfMissing = true)
public class PersonTableMigrator implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(PersonTableMigrator.class);

	private final JdbcTemplate jdbcTemplate;

	private final SchemaInspector schema;

	public PersonTableMigrator(JdbcTemplate jdbcTemplate, SchemaInspector schema) {
		this.jdbcTemplate = jdbcTemplate;
		this.schema = schema;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (schema.tableExists("person")) {
			if (schema.columnExists("person", "contacts")) {
				log.debug("Person table already up to date; skipping");
				return;
			}
			log.info("Extending existing person table with contacts ...");
			jdbcTemplate.update("ALTER TABLE person ADD COLUMN contacts JSONB");
			log.info("Person table extended");
			return;
		}
		log.info("Creating person table ...");

		jdbcTemplate.update("CREATE TABLE public.person (" + "id BIGSERIAL PRIMARY KEY," + "name JSONB NOT NULL,"
				+ "password JSONB NOT NULL," + "permissions JSONB NOT NULL," + "roles JSONB," + "contacts JSONB,"
				+ "settings JSONB," + "registered TIMESTAMPTZ NOT NULL DEFAULT now()," + "updated TIMESTAMPTZ" + ")");

		jdbcTemplate.update("CREATE UNIQUE INDEX idx_person_login ON person ((name->>'login'))");

		log.info("Person table created");
	}

}

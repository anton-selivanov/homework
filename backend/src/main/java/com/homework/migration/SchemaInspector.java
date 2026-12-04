package com.homework.migration;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Introspection helpers for the boot-time schema steps: "does this table / column exist
 * yet?" — the guard every migration uses to stay a no-op on a fresh or already-migrated
 * database (each step's presence check must be written once, not per migrator).
 */
@Component
public class SchemaInspector {

	private final JdbcTemplate jdbcTemplate;

	public SchemaInspector(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	/** Whether the schema exists in the current database. */
	public boolean schemaExists(String schema) {
		Boolean exists = jdbcTemplate.queryForObject("SELECT to_regnamespace(?) IS NOT NULL", Boolean.class, schema);
		return Boolean.TRUE.equals(exists);
	}

	/** Whether the table exists in the current database. */
	public boolean tableExists(String table) {
		Boolean exists = jdbcTemplate.queryForObject("SELECT to_regclass(?) IS NOT NULL", Boolean.class, table);
		return Boolean.TRUE.equals(exists);
	}

	/**
	 * Whether the table exists in a <b>specific</b> schema (schema-qualified, so it does
	 * not fall through the {@code search_path}).
	 */
	public boolean tableInSchema(String schema, String table) {
		Boolean exists = jdbcTemplate.queryForObject("SELECT to_regclass(?) IS NOT NULL", Boolean.class,
				schema + "." + table);
		return Boolean.TRUE.equals(exists);
	}

	/** Whether the column exists on the table in the current database. */
	public boolean columnExists(String table, String column) {
		Boolean exists = jdbcTemplate.queryForObject(
				"SELECT EXISTS(SELECT 1 FROM information_schema.columns WHERE table_name = ? AND column_name = ?)",
				Boolean.class, table, column);
		return Boolean.TRUE.equals(exists);
	}

}

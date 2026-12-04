package com.homework.service.record;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/**
 * The single owner of the {@code record} row SQL (the {@code *Store} rule this codebase
 * applies to the other 5-tables): every append-only fact in the app — a habit tick
 * ({@link HabitRecorder}), a quiz submission ({@link SubmitRecorder}), a task-state
 * change ({@link TaskStateRecorder}), a habit reset/seed ({@link HabitStateRecorder}),
 * and an audit event ({@link AuditRecordWriter}) — inserts through this one statement, so
 * the row shape and the "commit-or-roll-back with the caller's transaction" contract
 * cannot drift between the recorders.
 *
 * <p>
 * The insert runs in the <em>caller's</em> transaction; it opens none of its own. A
 * rolled-back business operation drops its record with it; a failed record write rolls
 * back the business operation.
 */
@Component
public class RecordStore {

	private final JdbcTemplate jdbcTemplate;

	public RecordStore(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	/**
	 * One append-only {@code record} row.
	 * @param id the record's id (a fresh UUID per fact — append-only, P6)
	 * @param event the fact's event name (a {@link RecordEvents} constant, or an
	 * {@code AuditAction} name for audit entries)
	 * @param actorId the acting person (the typed {@code actor} edge), or null for a
	 * system fact
	 * @param details the JSONB document (the shared {@link RecordDetails} shapes), or
	 * null for a fact with none
	 * @param occurred when the fact happened (NOT NULL)
	 */
	public void insert(UUID id, String event, Long actorId, String details, Instant occurred) {
		jdbcTemplate.update(
				"INSERT INTO record (id, event, actor, details, occurred) VALUES (?, ?, ?, ?::jsonb, ?::timestamptz)",
				id, event, actorId, details, Timestamp.from(occurred));
	}

}

package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * The audit trail's write-time recorder (refactor plan step 6.1, slice 8): one audit
 * event becomes one append-only record — the action as the event, the person as the typed
 * actor edge, the shared note shape in details — silently skipped when the 5-table
 * targets are missing (a test schema without them).
 */
class AuditRecordWriterTest {

	private final JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);

	private final ObjectMapper mapper = new ObjectMapper();

	private final AuditRecordWriter writer = new AuditRecordWriter(mapper, new RecordStore(jdbcTemplate));

	@Test
	void recordsTheActionWithThePersonActorAndTheNoteShape() {
		writer.recordAudit("POST_CREATE", 7L, "created post 3");

		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("POST_CREATE"), eq(7L),
				argThat((String s) -> s.contains("\"note\"") && s.contains("\"created post 3\"")),
				any(java.sql.Timestamp.class));
	}

	@Test
	void aJsonDetailsObjectPassesThroughAsIs() {
		writer.recordAudit("cleanup", 7L, "{\"removed\":2}");

		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("cleanup"), eq(7L),
				argThat((String s) -> s.contains("\"removed\":2") && !s.contains("\"note\"")),
				any(java.sql.Timestamp.class));
	}

	@Test
	void aSystemEventHasANullActorAndBlankDetailsAreNull() {
		writer.recordAudit("login", null, "  ");

		verify(jdbcTemplate).update(contains("INSERT INTO record"), any(UUID.class), eq("login"), isNull(), isNull(),
				any(java.sql.Timestamp.class));
	}

}

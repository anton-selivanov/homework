package com.homework.service.assignment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.homework.carrier.Errand;
import com.homework.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * The errand write path: the single owner of the {@code errand}→{@code assignment} row
 * shape, the single-row upsert, and the delete — in the <em>caller's</em> transaction, so
 * an errand write and its ticket commit or roll back together.
 *
 * <p>
 * It owns the row shape ({@link ErrandUpsert}): the write path calls {@link #writeErrand}
 * / {@link #writeArchive} / {@link #removeErrand}.
 *
 * <p>
 * The archive state ({@code specs.archivedAt}) is the ticket's own — the write path never
 * reads any other state row for it: {@link #writeErrand} preserves the stamp the ticket
 * already carries (a fresh ticket stamps none), and {@link #writeArchive} takes it as an
 * explicit intent ({@code archive} → now, {@code unarchive} → cleared).
 */
@Component
public class AssignmentWrites {

	private static final Logger log = LoggerFactory.getLogger(AssignmentWrites.class);

	private final JdbcTemplate jdbcTemplate;

	private final ObjectMapper objectMapper;

	public AssignmentWrites(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
	}

	/**
	 * The single-row persistence of an errand upsert payload: the archive state is read
	 * back from the ticket's own {@code specs.archivedAt} (preserved across the upsert).
	 */
	public void upsertRow(ErrandUpsert e) {
		upsertRow(e, () -> existingArchivedAtFor(e.id()));
	}

	/**
	 * The write path's single-row persistence from the already-saved {@link Errand}:
	 * builds the upsert payload from the carrier's fields and upserts it, preserving the
	 * archive state the ticket already carries (a fresh ticket stamps none).
	 */
	public void writeErrand(Errand errand) {
		upsertRow(toRow(errand), () -> existingArchivedAtFor(errand.getId()));
	}

	/**
	 * The write path's archive re-stamp: the archive state is the <em>explicit
	 * intent</em> of the caller — {@code archive} passes the instant it stamped,
	 * {@code unarchive} passes {@code null} — and is never re-read from anywhere else.
	 */
	public void writeArchive(Errand errand, Instant archivedAt) {
		upsertRow(toRow(errand), () -> archivedAt);
	}

	/**
	 * The single-row upsert: the guards, the stable id, and the {@code INSERT ... ON
	 * CONFLICT}. The archive state arrives as a supplier, evaluated only when the write
	 * runs.
	 */
	private void upsertRow(ErrandUpsert e, Supplier<Instant> archivedAt) {
		if (e.assigneeId() == null) {
			log.warn("Assignment write: errand {} has no assignee; not writing its ticket (assignee is NOT NULL)",
					e.id());
			return;
		}
		UUID id = assignmentFor(e.id());
		jdbcTemplate.update(
				"INSERT INTO assignment (id, kinds, name, authors, \"references\", assignee, specs, created,"
						+ " updated) VALUES (?, ?::jsonb, ?, ?::jsonb, ?::jsonb, ?, ?::jsonb, ?::timestamptz,"
						+ " ?::timestamptz)"
						+ " ON CONFLICT (id) DO UPDATE SET kinds = EXCLUDED.kinds, name = EXCLUDED.name,"
						+ " authors = EXCLUDED.authors, \"references\" = EXCLUDED.\"references\","
						+ " assignee = EXCLUDED.assignee, specs = EXCLUDED.specs, updated = EXCLUDED.updated",
				id, kindJson(e.kind()), e.title(), authorsJson(e.authorId()), referencesJson(e), e.assigneeId(),
				specs(e, archivedAt.get()), timestamp(createdFor(e)), timestamp(updatedFor(e)));
	}

	/**
	 * The ticket row built from the already-saved errand carrier (the write path's
	 * shape).
	 */
	public static ErrandUpsert toRow(Errand errand) {
		return new ErrandUpsert(errand.getId(), errand.getKind().name(), errand.getAssigneeId(), errand.getQuizId(),
				Boolean.TRUE.equals(errand.getQuizShuffle()), errand.getDueAt(),
				Boolean.TRUE.equals(errand.getIsRecurring()), errand.getRecurrenceRule(), errand.getTitle(),
				errand.getAuthorId(), errand.getCreatedAt(), errand.getUpdatedAt());
	}

	/**
	 * The write path's delete: removes the assignment row for the given base product id —
	 * a no-op when the row was never written (the base product is not a ticket's base).
	 */
	public void removeErrand(UUID baseProductId) {
		List<UUID> ids = jdbcTemplate.query("SELECT a.id FROM assignment a WHERE a.references #>> '{base,0}' = ?",
				(rs, n) -> rs.getObject("id", UUID.class), baseProductId.toString());
		if (ids.isEmpty()) {
			return;
		}
		jdbcTemplate.update("DELETE FROM assignment WHERE id = ?", ids.get(0));
	}

	// ------------------------------------------------------------------
	// Row shape (the single source of truth for the ticket upsert)
	// ------------------------------------------------------------------

	/**
	 * An errand row's upsert payload (with its post base fields) — built by the write
	 * path from the {@link Errand} carrier ({@link #toRow}).
	 */
	public record ErrandUpsert(UUID id, String kind, Long assigneeId, UUID quizId, boolean quizShuffle, Instant dueAt,
			boolean recurring, String recurrenceRule, String title, Long authorId, Instant createdAt,
			Instant updatedAt) {

	}

	/**
	 * The errand kind → the 5-table model's kind id ({@code [kind]}).
	 */
	private String kindJson(String kind) {
		return Json.kindJson(objectMapper, kindOf(kind));
	}

	/** The errand kind → the 5-table model's kind id. */
	private static String kindOf(String kind) {
		return switch (kind) {
			case "HABIT" -> "habit";
			case "QUIZ" -> "quiz-take";
			default -> "task-do";
		};
	}

	/** {@code [author_id]} when the row has an author; {@code []} otherwise. */
	private String authorsJson(Long authorId) {
		return authorId == null ? emptyListJson() : Json.serialize(objectMapper, List.of(authorId));
	}

	/**
	 * The ticket's native product links, as the {@code references} object the 5-table
	 * model carries ({@code docs/DATA_MODEL.md} §4.3): {@code base} is the errand's post
	 * base product (its id space, media home and content-search home), and {@code quiz}
	 * (QUIZ tickets only) is the linked quiz bank.
	 */
	private String referencesJson(ErrandUpsert e) {
		ObjectNode refs = objectMapper.createObjectNode();
		if (e.id() != null) {
			refs.set("base", objectMapper.createArrayNode().add(e.id().toString()));
		}
		if ("QUIZ".equals(e.kind()) && e.quizId() != null) {
			refs.set("quiz", objectMapper.createArrayNode().add(e.quizId().toString()));
		}
		if (refs.isEmpty()) {
			log.warn("Assignment write: errand {} has no base/quiz links; its assignment files without them", e.id());
		}
		return refs.toString();
	}

	/**
	 * The errand's {@code specs} document: {@code due} (ISO-8601) when the row has one,
	 * {@code recurrence:{rrule}} when it recurs, {@code shuffle} for a QUIZ errand with
	 * the display setting on, and {@code archivedAt} (ISO-8601) while the instance is
	 * archived.
	 */
	private String specs(ErrandUpsert e, Instant archivedAt) {
		ObjectNode spec = objectMapper.createObjectNode();
		if (e.dueAt() != null) {
			spec.put("due", e.dueAt().toString());
		}
		if (e.recurring() && e.recurrenceRule() != null && !e.recurrenceRule().isBlank()) {
			spec.putObject("recurrence").put("rrule", e.recurrenceRule());
		}
		if ("QUIZ".equals(e.kind()) && e.quizShuffle()) {
			spec.put("shuffle", true);
		}
		if (archivedAt != null) {
			spec.put("archivedAt", archivedAt.toString());
		}
		return spec.toString();
	}

	/**
	 * The archive state the ticket already carries — its own {@code specs.archivedAt}
	 * (self-consistent: the write path reads its own table); {@code null} for a fresh
	 * ticket (no row yet).
	 */
	private Instant existingArchivedAtFor(UUID errandId) {
		List<Instant> stamps = jdbcTemplate.query(
				"SELECT a.specs->>'archivedAt' AS stamp FROM assignment a" + " WHERE a.references #>> '{base,0}' = ?",
				(rs, n) -> {
					String stamp = rs.getString("stamp");
					return stamp == null ? null : Instant.parse(stamp);
				}, errandId.toString());
		return stamps.isEmpty() ? null : stamps.get(0);
	}

	/** The empty JSON list — the list columns for rows without a value. */
	private String emptyListJson() {
		return Json.serialize(objectMapper, List.of());
	}

	/** The base row's creation time (defensive fallback). */
	private static Instant createdFor(ErrandUpsert e) {
		return e.createdAt() != null ? e.createdAt() : Instant.now();
	}

	/** The base row's update time (falling back to its creation time). */
	private static Instant updatedFor(ErrandUpsert e) {
		return e.updatedAt() != null ? e.updatedAt() : createdFor(e);
	}

	/**
	 * The stable assignment id for the given base product: the ticket that carries it
	 * when one exists yet (a re-write), a fresh UUID on the first write.
	 */
	private UUID assignmentFor(UUID baseProductId) {
		List<UUID> ids = jdbcTemplate.query("SELECT a.id FROM assignment a WHERE a.references #>> '{base,0}' = ?",
				(rs, n) -> rs.getObject("id", UUID.class), baseProductId.toString());
		return ids.isEmpty() ? UUID.randomUUID() : ids.get(0);
	}

	/** Binds an {@link Instant} as a driver-compatible {@code Timestamp} (null-safe). */
	private static Timestamp timestamp(Instant instant) {
		return instant == null ? null : Timestamp.from(instant);
	}

}

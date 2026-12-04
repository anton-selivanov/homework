package com.homework.service.record;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.homework.productkinds.ProofKind;
import com.homework.productkinds.ProofSpec;
import com.homework.productkinds.SpecValidator;
import com.homework.service.assignment.AssignmentIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The recurring (habit) lifecycle writer: a habit tick is the assignee's response — one
 * append-only {@code proof} product (the evidence post as a {@code references} link, the
 * doer as author) — plus one append-only {@code record} with event {@code completion}
 * carrying the <b>streak</b> (DATA_MODEL §4.4: {@code completion → { durationMin, streak,
 * assignmentId }}). The streak is <b>derived from records</b>, not a mutable counter: the
 * distinct tick days (UTC) of this assignment — the live {@code completion} events
 * <i>and</i> the {@code state} records this assignment carries — are read from the
 * {@code record} table and the consecutive-day run ending on the tick's day is counted.
 * When the assignment cannot be resolved (no resolvable {@code references.base} link),
 * the caller's streak counter is recorded as a fallback.
 *
 * <p>
 * The call site runs inside the completion's transaction
 * ({@code ErrandHabitService.completeHabit}), so the tick's proof product and its
 * completion record commit or roll back with the business operation — the record is the
 * work history.
 *
 * <p>
 * Append-only (P6/D8): each tick adds one proof product and one record; nothing here is
 * ever updated or removed.
 */
@Component
public class HabitRecorder {

	private static final Logger log = LoggerFactory.getLogger(HabitRecorder.class);

	/** The {@code kinds} column value of a proof product. */
	private static final String KINDS = "[\"proof\"]";

	private final JdbcTemplate jdbcTemplate;

	private final ObjectMapper objectMapper;

	private final AssignmentIds assignmentIds;

	private final RecordStore recordStore;

	public HabitRecorder(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, AssignmentIds assignmentIds,
			RecordStore recordStore) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
		this.assignmentIds = assignmentIds;
		this.recordStore = recordStore;
	}

	/**
	 * Records one habit tick: a {@code proof} product (the evidence post as a references
	 * link, the doer as author), then one append-only {@code completion} record (the
	 * streak, the proof references, and the {@code assignmentId}) — in the caller's
	 * transaction.
	 * @param errandId the errand (its post base) the tick belongs to (the
	 * {@code assignmentId} reference)
	 * @param doerId the assignee — the typed person edge (the record's actor and the
	 * proof's author), or null
	 * @param proofPostId the evidence post (the {@code references} link target — its id
	 * IS its product id)
	 * @param habitName the errand's title (the proof product's {@code name})
	 * @param fallbackStreak the caller's streak counter — recorded only when the
	 * assignment cannot be resolved (otherwise the streak is derived from records)
	 * @param occurred the tick time (the UTC day it counts toward; {@code occurred} is
	 * NOT NULL)
	 */
	public void recordHabitTick(UUID errandId, Long doerId, UUID proofPostId, String habitName, int fallbackStreak,
			Instant occurred) {
		LocalDate today = occurred.atZone(ZoneOffset.UTC).toLocalDate();
		UUID assignmentId = assignmentIds.assignmentIdFor(errandId);
		int streak = assignmentId == null ? fallbackStreak : streakFromRecords(assignmentId, today);

		// The response: the evidence is a product (one proof per tick — a genuinely
		// new product).
		UUID proofId = UUID.randomUUID();
		ProofSpec spec = ProofSpec.defaults();
		JsonNode specs = objectMapper.valueToTree(spec);
		SpecValidator.requireValid(objectMapper, new ProofKind(), specs);
		String references = null;
		if (proofPostId != null) {
			references = objectMapper.createObjectNode()
				.set("links", objectMapper.createArrayNode().add(proofPostId.toString()))
				.toString();
		}
		jdbcTemplate.update(
				"INSERT INTO product (id, kinds, name, body, authors, subjects, \"references\", specs, created, updated)"
						+ " VALUES (?, ?::jsonb, ?, ?, ?::jsonb, '[]'::jsonb, ?::jsonb, ?::jsonb, ?::timestamptz, ?::timestamptz)",
				proofId, KINDS, habitName, null, doerId == null ? "[]" : "[" + doerId + "]", references,
				specs.toString(), Timestamp.from(occurred), Timestamp.from(occurred));

		// The fact: append-only completion, the streak + references in details.
		ObjectNode details = objectMapper.createObjectNode();
		details.put("streak", streak);
		details.put("proofPostId", proofPostId.toString());
		details.put("proofProductId", proofId.toString());
		if (assignmentId != null) {
			details.put("assignmentId", assignmentId.toString());
		}
		recordStore.insert(UUID.randomUUID(), RecordEvents.COMPLETION, doerId, details.toString(), occurred);
		log.info("Habit tick on errand {} recorded: a proof product + a completion record (streak={})", errandId,
				streak);
	}

	/**
	 * The streak ending on {@code today}, <b>derived from records</b> (not a counter):
	 * the consecutive-day run of distinct tick days (UTC) for this assignment ending on
	 * the day before {@code today} (the tick itself is not in the table yet), plus the
	 * tick day — i.e. one + the run ending yesterday. A gap breaks the run at one.
	 */
	private int streakFromRecords(UUID assignmentId, LocalDate today) {
		List<LocalDate> days = jdbcTemplate.query(
				"SELECT (occurred AT TIME ZONE 'UTC')::date AS tick_day FROM record"
						+ " WHERE details->>'assignmentId' = ? AND event IN " + RecordEvents.TICK_EVENTS,
				(rs, n) -> rs.getDate("tick_day").toLocalDate(), assignmentId.toString());
		Set<LocalDate> tickDays = new HashSet<>(days);
		int streak = 1;
		LocalDate d = today.minusDays(1);
		while (tickDays.contains(d)) {
			streak++;
			d = d.minusDays(1);
		}
		return streak;
	}

}

package com.homework.service.record;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.service.assignment.AssignmentIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The record model's state reads: the per-errand state views the wire serves — the SIMPLE
 * checklist's done/proof states, the HABIT streak state, the QUIZ submission history, and
 * the ticket's archive state — are derived from the append-only {@code record} rows (and
 * the assignment's own {@code specs.archivedAt}), applying the same rules the frontend's
 * {@code toErrandDetail} applies: newest-wins, a {@code reset} record un-completing its
 * day, the longest streak as the longest consecutive-day run of tick days (the recorder's
 * own rule).
 *
 * <p>
 * Scoped by the {@code details.assignmentId} fact (thing-edges are data, D9) through the
 * ticket's {@code references.base} link — an errand without a ticket simply has no state.
 */
@Component
public class RecordStateReader {

	private static final Logger log = LoggerFactory.getLogger(RecordStateReader.class);

	private final JdbcTemplate jdbcTemplate;

	private final ObjectMapper objectMapper;

	private final AssignmentIds assignmentIds;

	public RecordStateReader(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper, AssignmentIds assignmentIds) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
		this.assignmentIds = assignmentIds;
	}

	/**
	 * The HABIT streak state: the current streak (the newest tick's recorded
	 * {@code streak} — the recorder derives it from records — else its {@code score}),
	 * the longest streak (the longest consecutive-day run of tick days, at least any
	 * recorded {@code total}), and the last completion day (cleared by a newer
	 * {@code reset} record — the "done today" un-completion).
	 */
	public record HabitState(Integer currentStreak, Integer longestStreak, LocalDate lastCompletedAt,
			boolean doneToday) {

	}

	/**
	 * One QUIZ take: the submission fact (score 0.0–1.0 + total) with its time, and the
	 * per-question {@code answers} array (JSON) when the record carries one.
	 */
	public record Submission(Instant submittedAt, double score, int total, String answersJson) {

	}

	/**
	 * The checklist's current task-state array JSON — the {@code details.answers} of the
	 * newest {@code state} record that carries one (the FE's newest-wins rule);
	 * {@code null} when the checklist has no state record yet (degrades to all not-done).
	 */
	public String taskStateArray(UUID errandId) {
		return taskStateArrays(Set.of(errandId)).get(errandId);
	}

	/** The checklist states of each errand (absent = no state record yet). */
	public Map<UUID, String> taskStateArrays(Collection<UUID> errandIds) {
		Map<UUID, String> out = new HashMap<>();
		for (Map.Entry<UUID, UUID> e : assignmentsFor(errandIds)) {
			String state = taskState(factsFor(e.getValue()));
			if (state != null) {
				out.put(e.getKey(), state);
			}
		}
		return out;
	}

	/** The HABIT streak state of each errand (absent = never completed). */
	public Map<UUID, HabitState> habitStates(Collection<UUID> errandIds) {
		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		Map<UUID, HabitState> out = new HashMap<>();
		for (Map.Entry<UUID, UUID> e : assignmentsFor(errandIds)) {
			HabitState state = habitState(factsFor(e.getValue()), today);
			if (state != null) {
				out.put(e.getKey(), state);
			}
		}
		return out;
	}

	/** The QUIZ submission history of each errand, newest first (empty = none). */
	public Map<UUID, List<Submission>> submissions(Collection<UUID> errandIds) {
		Map<UUID, List<Submission>> out = new HashMap<>();
		for (Map.Entry<UUID, UUID> e : assignmentsFor(errandIds)) {
			out.put(e.getKey(), submissionsOf(factsFor(e.getValue())));
		}
		return out;
	}

	/**
	 * The archive state of each errand's current instance — the ticket's own
	 * {@code specs.archivedAt} (the write path stamps it with the archive/unarchive
	 * intent); absent while the instance is active.
	 */
	public Map<UUID, Instant> archivedAt(Collection<UUID> errandIds) {
		if (errandIds == null || errandIds.isEmpty()) {
			return Map.of();
		}
		String in = errandIds.stream().map(id -> "'" + id + "'").reduce((a, b) -> a + "," + b).orElse("''");
		List<Object[]> rows = jdbcTemplate.query(
				"SELECT a.references #>> '{base,0}' AS base, a.specs->>'archivedAt' AS stamp FROM assignment a"
						+ " WHERE a.references #>> '{base,0}' IN (" + in + ")",
				(rs, n) -> new Object[] { rs.getString("base"), rs.getString("stamp") });
		Map<UUID, Instant> out = new HashMap<>();
		for (Object[] row : rows) {
			String base = (String) row[0];
			String stamp = (String) row[1];
			if (base != null && !base.isBlank() && stamp != null && !stamp.isBlank()) {
				out.put(UUID.fromString(base), Instant.parse(stamp));
			}
		}
		return out;
	}

	/**
	 * The errands whose checklist state currently names {@code postId} as a task's proof
	 * — the targets of a proof clear when that post is deleted.
	 */
	public List<UUID> errandsReferencingProof(UUID postId) {
		if (postId == null) {
			return List.of();
		}
		// No `details ? 'answers'` guard: the `?` is the JSONB contains-key operator but
		// also a JDBC placeholder — the driver would bind the id into it. Rows without
		// an answers array are excluded anyway (jsonb_array_elements of NULL is empty).
		// The base link resolves as text (references.base is a UUID string; a record
		// naming a non-UUID assignment must fall away, not error the cast).
		return jdbcTemplate.query("SELECT DISTINCT a.references #>> '{base,0}' FROM record r"
				+ " JOIN assignment a ON a.id::text = r.details->>'assignmentId'" + " WHERE r.event = 'state'"
				+ " AND EXISTS (SELECT 1 FROM jsonb_array_elements(r.details->'answers') el"
				+ " WHERE el->>'proofId' = CAST(? AS text))", (rs, n) -> {
					String base = rs.getString(1);
					return base == null || base.isBlank() ? null : UUID.fromString(base);
				}, postId);
	}

	// ------------------------------------------------------------------
	// Pure derivation (the FE's toErrandDetail rules over an errand's record facts —
	// no database access, so it is unit-testable in isolation; the readers above do
	// the record/assignment I/O and hand the derived facts to these rules).
	// ------------------------------------------------------------------

	/**
	 * One record's derived inputs: the event, its parsed {@code details} tree, and time.
	 */
	record Fact(String event, JsonNode details, Instant occurred) {

	}

	/**
	 * The errand's records as derivation facts, newest first (empty when unresolvable).
	 */
	private List<Fact> factsFor(UUID assignmentId) {
		return recordsFor(assignmentId).stream().map(r -> new Fact(r.event(), details(r), r.occurred())).toList();
	}

	/**
	 * The checklist's current state (the newest state record's answers array), or
	 * {@code null}.
	 */
	static String taskState(List<Fact> facts) {
		for (Fact f : facts) { // newest first
			if (!RecordEvents.STATE.equals(f.event())) {
				continue;
			}
			JsonNode answers = f.details().path("answers");
			if (answers.isArray()) {
				return answers.toString();
			}
			break; // the newest state record is the current state
		}
		return null;
	}

	/** The QUIZ takes (the score+total facts, newest first). */
	static List<Submission> submissionsOf(List<Fact> facts) {
		List<Submission> subs = new ArrayList<>();
		for (Fact f : facts) { // newest first
			JsonNode d = f.details();
			// The take is the fact itself (the FE's score+total rule) — an archive
			// stamp or a state fact never counts.
			if (!d.path("score").isNumber() || !d.path("total").isNumber()) {
				continue;
			}
			JsonNode answers = d.path("answers");
			subs.add(new Submission(f.occurred(), d.path("score").asDouble(), d.path("total").asInt(),
					answers.isArray() ? answers.toString() : null));
		}
		return subs;
	}

	/**
	 * The habit state (the newest tick's streak/score, the longest run, the reset rule),
	 * or {@code null}.
	 */
	static HabitState habitState(List<Fact> facts, LocalDate today) {
		List<Fact> ticks = facts.stream()
			.filter(f -> RecordEvents.COMPLETION.equals(f.event()) || RecordEvents.STATE.equals(f.event()))
			.filter(f -> {
				JsonNode d = f.details();
				return d.has("streak") || d.has("score");
			})
			.toList();
		if (ticks.isEmpty()) {
			return null;
		}
		JsonNode newest = ticks.get(0).details();
		int current = newest.has("streak") ? newest.path("streak").asInt(1)
				: (newest.has("score") ? newest.path("score").asInt(1) : 1);
		Set<LocalDate> days = new HashSet<>();
		int longestSeen = 0;
		for (Fact t : ticks) {
			days.add(utcDay(t.occurred()));
			JsonNode d = t.details();
			if (d.has("total")) {
				longestSeen = Math.max(longestSeen, d.path("total").asInt(0));
			}
		}
		LocalDate lastCompleted = utcDay(ticks.get(0).occurred());
		// A reset un-completes the day (the FE's rule): it is not itself a tick, and a
		// reset newer than the newest tick clears the "done today" marker.
		boolean reset = facts.stream()
			.anyMatch(f -> RecordEvents.RESET.equals(f.event()) && f.occurred().isAfter(ticks.get(0).occurred()));
		if (reset) {
			lastCompleted = null;
		}
		return new HabitState(current, Math.max(longestRun(days), longestSeen), lastCompleted,
				lastCompleted != null && today.equals(lastCompleted));
	}

	/** The longest consecutive-day run over a set of days (0 for an empty set). */
	static int longestRun(Set<LocalDate> days) {
		if (days.isEmpty()) {
			return 0;
		}
		List<LocalDate> sorted = days.stream().sorted().toList();
		int longest = 1;
		int run = 1;
		for (int i = 1; i < sorted.size(); i++) {
			run = sorted.get(i).equals(sorted.get(i - 1).plusDays(1)) ? run + 1 : 1;
			longest = Math.max(longest, run);
		}
		return longest;
	}

	/** An {@code Instant} as its UTC day (null-safe). */
	static LocalDate utcDay(Instant instant) {
		return instant == null ? null : instant.atZone(ZoneOffset.UTC).toLocalDate();
	}

	// ------------------------------------------------------------------
	// Record + bridge plumbing
	// ------------------------------------------------------------------

	/**
	 * The assignment tickets of the given errands (via the ticket's native
	 * {@code references.base} link); empty when none of the errands has a ticket.
	 */
	private List<Map.Entry<UUID, UUID>> assignmentsFor(Collection<UUID> errandIds) {
		if (errandIds == null || errandIds.isEmpty()) {
			return List.of();
		}
		return new ArrayList<>(assignmentIds.assignmentsFor(errandIds).entrySet());
	}

	/**
	 * The records naming the given assignment, newest first (empty when unresolvable).
	 */
	private List<RecordRow> recordsFor(UUID assignmentId) {
		if (assignmentId == null) {
			return List.of();
		}
		return jdbcTemplate.query(
				"SELECT event, details, occurred FROM record WHERE details->>'assignmentId' = ?"
						+ " ORDER BY occurred DESC",
				(rs, n) -> new RecordRow(rs.getString("event"), rs.getString("details"),
						timestampOrNull(rs, "occurred")),
				assignmentId.toString());
	}

	/**
	 * A record's {@code details} as a tree (null/blank/malformed → an empty object —
	 * D22).
	 */
	private JsonNode details(RecordRow r) {
		if (r.details() == null || r.details().isBlank()) {
			return objectMapper.createObjectNode();
		}
		try {
			JsonNode node = objectMapper.readTree(r.details());
			return node == null ? objectMapper.createObjectNode() : node;
		}
		catch (Exception e) {
			log.warn("Record state read: malformed details on a record; treating it as fact-less");
			return objectMapper.createObjectNode();
		}
	}

	/**
	 * A nullable {@code timestamptz} column (this driver cannot read it as
	 * {@code Instant} directly).
	 */
	private static Instant timestampOrNull(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
		java.sql.Timestamp t = rs.getTimestamp(column);
		return t == null ? null : t.toInstant();
	}

	/**
	 * One {@code record} row (the fact + its details + time) for the state derivation.
	 */
	private record RecordRow(String event, String details, Instant occurred) {

	}

}

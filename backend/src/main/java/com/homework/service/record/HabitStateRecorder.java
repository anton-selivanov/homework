package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.homework.service.assignment.AssignmentIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * The HABIT state's write-time recorder: the two places a habit's streak state mutates
 * outside the tick — the "done today" reset when its proof post is deleted
 * ({@code ReportService}) and the seeded initial streak ({@code ErrandHabitSeeding}) —
 * append their fact to {@code record} in the caller's transaction, exactly like
 * {@link TaskStateRecorder} for the SIMPLE checklist.
 *
 * <p>
 * Two distinct events, on purpose: the seeded initial streak is a {@code state} record
 * ({@code score} / {@code total} / {@code assignmentId}, {@code occurred} the last
 * completion day) — the same shape the read-side streak derivation parses. The reset is a
 * {@code reset} record — NOT a {@code state} one: the tick-day derivation
 * ({@link HabitRecorder}'s streak rule and the detail read) counts every {@code state} /
 * {@code completion} record's day as a tick, and a reset is the <em>un</em>-completion of
 * that day, so it must not extend the run. Its details carry the same shape plus the
 * cleared flag ({@code updatedAt: null}).
 *
 * <p>
 * Silently skipped when the 5-table targets are missing (a unit-test database without
 * them).
 */
@Component
public class HabitStateRecorder {

	private static final Logger log = LoggerFactory.getLogger(HabitStateRecorder.class);

	private final ObjectMapper objectMapper;

	private final AssignmentIds assignmentIds;

	private final RecordStore recordStore;

	public HabitStateRecorder(ObjectMapper objectMapper, AssignmentIds assignmentIds, RecordStore recordStore) {
		this.objectMapper = objectMapper;
		this.assignmentIds = assignmentIds;
		this.recordStore = recordStore;
	}

	/**
	 * Records a habit state fact as one append-only {@code record} in the caller's
	 * transaction.
	 * @param errandId the errand (its post base) the state belongs to (the
	 * {@code assignmentId} lookup key)
	 * @param doerId the person the state belongs to (the errand's assignee), or null for
	 * a system fact (the seed)
	 * @param score the state's {@code score} (the current streak), or null
	 * @param totalCount the state's {@code total} (the longest streak), or null
	 * @param event the fact's event name: {@link RecordEvents#STATE} (the seeded initial
	 * streak) or {@link RecordEvents#RESET} (the cleared "done today"; see the class note
	 * for why this is its own event)
	 * @param cleared when true the details carry {@code updatedAt: null} (the "done
	 * today" marker is gone)
	 * @param occurred when the fact happened — the seeded last-completion day, or "now"
	 * when the fact is the reset itself
	 */
	public void recordHabitState(UUID errandId, Long doerId, Double score, Integer totalCount, String event,
			boolean cleared, Instant occurred) {
		ObjectNode d = objectMapper.createObjectNode();
		if (score != null) {
			d.put("score", score);
		}
		if (totalCount != null) {
			d.put("total", totalCount);
		}
		if (cleared) {
			d.putNull("updatedAt");
		}
		UUID assignmentId = assignmentIds.assignmentIdFor(errandId);
		if (assignmentId != null) {
			d.put("assignmentId", assignmentId.toString());
		}
		String detailsJson = d.isEmpty() ? null : d.toString();
		Instant when = occurred != null ? occurred : Instant.now();
		recordStore.insert(UUID.randomUUID(), event, doerId, detailsJson, when);
		log.info("Habit {} recorded on errand {}", event, errandId);
	}

}

package com.homework.service.record;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.homework.service.assignment.AssignmentIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * The SIMPLE checklist's state recorder: the checklist's done/proof state is carried by
 * the errand's {@code state} records — but the {@code record} table is append-only (P6:
 * corrections are <em>new</em> records), so every state mutation re-records the
 * checklist's current TaskState array as a fresh {@code state} record instead of touching
 * the previous one. The detail read (the frontend's {@code toErrandDetail}) takes the
 * newest such record as the current checklist state — the same "state in record,
 * structure in product" split as the habit ticks ({@code completion} records) and the
 * quiz takes (the {@code submission} / {@code score} records the recorders here already
 * write).
 *
 * <p>
 * The call site runs inside the task mutation's transaction
 * ({@code ErrandTaskService.withState}/{@code removeState}), so the record commits or
 * rolls back with the business operation — the record is the checklist's state.
 */
@Component
public class TaskStateRecorder {

	private static final Logger log = LoggerFactory.getLogger(TaskStateRecorder.class);

	private final ObjectMapper objectMapper;

	private final AssignmentIds assignmentIds;

	private final RecordStore recordStore;

	public TaskStateRecorder(ObjectMapper objectMapper, AssignmentIds assignmentIds, RecordStore recordStore) {
		this.objectMapper = objectMapper;
		this.assignmentIds = assignmentIds;
		this.recordStore = recordStore;
	}

	/**
	 * Re-records the checklist's current task-state array as one append-only
	 * {@code state} record ({@code details} {@code {answers, assignmentId}}) in the
	 * caller's transaction.
	 * @param errandId the errand (its post base) the checklist belongs to (the
	 * {@code assignmentId} lookup key)
	 * @param doerId the person acting (the errand's assignee), or null for a system fact
	 * @param answersJson the checklist's current TaskState array (JSON; blank = an empty
	 * checklist)
	 */
	public void recordTaskState(UUID errandId, Long doerId, String answersJson) {
		ObjectNode details = objectMapper.createObjectNode();
		if (answersJson != null && !answersJson.isBlank()) {
			try {
				JsonNode states = objectMapper.readTree(answersJson);
				details.set("answers", states);
			}
			catch (Exception e) {
				details.put("answers", answersJson);
			}
		}
		UUID assignmentId = assignmentIds.assignmentIdFor(errandId);
		if (assignmentId != null) {
			details.put("assignmentId", assignmentId.toString());
		}
		recordStore.insert(UUID.randomUUID(), RecordEvents.STATE, doerId, details.toString(), Instant.now());
		log.info("Errand {} checklist state recorded (a fresh state record)", errandId);
	}

}

package com.homework.service.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * The audit trail's write-time recorder: every audit event a write service records
 * becomes one append-only {@code record} event in the caller's transaction — the event is
 * the audited {@code "action"}, the actor the person (null for system entries),
 * {@code details} the shared note shape, and {@code occurred} "now".
 *
 * <p>
 * The record row IS the audit trail — the write (here) and the admin read
 * ({@code AuditService.list}) share it. The call site runs inside the audit write's
 * transaction ({@code AuditService.log}), so the record commits or rolls back with the
 * business operation.
 */
@Component
public class AuditRecordWriter {

	private static final Logger log = LoggerFactory.getLogger(AuditRecordWriter.class);

	private final ObjectMapper objectMapper;

	private final RecordStore recordStore;

	public AuditRecordWriter(ObjectMapper objectMapper, RecordStore recordStore) {
		this.objectMapper = objectMapper;
		this.recordStore = recordStore;
	}

	/**
	 * Records one audit event as an append-only {@code record} row in the caller's
	 * transaction.
	 * @param action the event name (e.g. {@code POST_CREATE})
	 * @param actorId the actor's person id (person ids are the reused identity ids), or
	 * null for a system event (e.g. a failed login for a non-existent user)
	 * @param detailsRaw the free-text details (a JSON object passes through, else it is
	 * wrapped as a {@code note} — the shared {@link RecordDetails} shape)
	 */
	public void recordAudit(String action, Long actorId, String detailsRaw) {
		String details = RecordDetails.noteDetails(objectMapper, detailsRaw);
		recordStore.insert(UUID.randomUUID(), action, actorId, details, Instant.now());
		log.info("Audit action {} recorded (actor={})", action, actorId);
	}

}

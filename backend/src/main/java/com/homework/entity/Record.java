package com.homework.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * An autofact in the 5-table model (see {@code docs/DATA_MODEL.md} §4.4) — a
 * machine-written, immutable fact about an action. Absorbs the progress/audit state.
 *
 * <p>
 * The row carries: {@code event} (the fact name: {@code score} / {@code submission} /
 * {@code completion} / {@code login} / {@code state} / …), {@code actor} (FK
 * {@code person(id)} — who did it; null for system events — the one *typed* edge),
 * {@code details} (JSONB: the fact itself and its references — the {@code assignmentId}
 * it discharges, the {@code productId}s it's about; may copy a product's body for a
 * stable, immutable snapshot), {@code occurred} (when it happened; app-set, immutable).
 *
 * <p>
 * <b>Append-only (P6):</b> no {@code updated} column and no update endpoint — records are
 * immutable, corrections are *new* records. There is deliberately no auditing listener
 * here.
 */
@Entity
@Table(name = "record")
public class Record {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	/**
	 * The fact name (required): {@code score}, {@code submission}, {@code completion}, …
	 */
	@Column(name = "event", nullable = false)
	private String event;

	/** Who did it (null for system events) — an FK to {@code person(id)}. */
	@Column(name = "actor")
	private Long actor;

	/**
	 * {@code {points, correct, total, pass, assignmentId, productId, ...}} — the fact
	 * itself and its references (thing-edges are data, D9/P6).
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "details", columnDefinition = "JSONB")
	private String details;

	/** When it happened (immutable; app-set, not user-editable). */
	@Column(name = "occurred", nullable = false, updatable = false)
	private Instant occurred;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public String getEvent() {
		return event;
	}

	public void setEvent(String event) {
		this.event = event;
	}

	public Long getActor() {
		return actor;
	}

	public void setActor(Long actor) {
		this.actor = actor;
	}

	public String getDetails() {
		return details;
	}

	public void setDetails(String details) {
		this.details = details;
	}

	public Instant getOccurred() {
		return occurred;
	}

	public void setOccurred(Instant occurred) {
		this.occurred = occurred;
	}

}

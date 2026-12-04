package com.homework.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

/**
 * A ticket in the 5-table model (see {@code docs/DATA_MODEL.md} §4.3) — the ball,
 * time-bounded: *what* (a product, in {@code references}) to *whom* ({@code assignee}),
 * from *whom* ({@code authors}), by *when* ({@code specs.due}). Absorbs the errand.
 *
 * <p>
 * The row carries: {@code kinds} (JSONB list — {@code quiz-take} / {@code task-do} /
 * {@code habit} / …; the *kind* is the obligation, D10), {@code name} (optional in
 * general, required for some kinds), {@code authors} (JSONB list of person refs — who set
 * it up), {@code references} (JSONB list of product refs — the product(s) it applies to /
 * draws from), {@code assignee} (FK {@code person(id)} — the one *typed* edge: who the
 * ball is with), {@code specs} (JSONB: {@code due}, {@code recurrence}, … — governed by
 * the product-kinds registry, {@code com.homework.productkinds}), {@code created} /
 * {@code updated} (app-managed).
 *
 * <p>
 * Requiredness (kinds/authors ≥ 1) and per-kind field rules are enforced by the backend
 * validators (D22), not by the DB.
 *
 * <p>
 * {@code references} is a reserved PostgreSQL keyword, so the column is created and
 * queried with quotes.
 */
@Entity
@Table(name = "assignment")
@EntityListeners(AuditingEntityListener.class)
public class Assignment {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	/**
	 * {@code ["habit"], ["quiz-take"], ["task-do"], ...} — the list of kinds (required, ≥
	 * 1 — enforced by the backend validators).
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "JSONB")
	private String kinds;

	/** Title (optional in general; required for some kinds, declared by the kind). */
	@Column(name = "name")
	private String name;

	/** {@code [person ids]} — who set it up (required, ≥ 1 — enforced by the backend). */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "JSONB")
	private String authors;

	/**
	 * {@code [product ids]} — the product(s) it applies to / draws from (the
	 * "what"/"from"). Quoted ({@code [references]}): {@code references} is a reserved
	 * PostgreSQL keyword.
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "[references]", columnDefinition = "JSONB")
	private String references;

	/**
	 * Who the ball is with (the "to") — the one *typed* edge, an FK to
	 * {@code person(id)}.
	 */
	@Column(name = "assignee", nullable = false)
	private Long assignee;

	/**
	 * {@code {due?, recurrence:{rrule,cadence}, ...}} — the kind-specific flesh, governed
	 * by the product-kinds registry (see {@code com.homework.productkinds}).
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "specs", columnDefinition = "JSONB")
	private String specs;

	/** Creation time (app-managed; auto-set on first insert). */
	@CreatedDate
	@Column(name = "created", nullable = false, updatable = false)
	private Instant created;

	/** Last modification time. */
	@LastModifiedDate
	@Column(name = "updated", nullable = false)
	private Instant updated;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public String getKinds() {
		return kinds;
	}

	public void setKinds(String kinds) {
		this.kinds = kinds;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getAuthors() {
		return authors;
	}

	public void setAuthors(String authors) {
		this.authors = authors;
	}

	public String getReferences() {
		return references;
	}

	public void setReferences(String references) {
		this.references = references;
	}

	public Long getAssignee() {
		return assignee;
	}

	public void setAssignee(Long assignee) {
		this.assignee = assignee;
	}

	public String getSpecs() {
		return specs;
	}

	public void setSpecs(String specs) {
		this.specs = specs;
	}

	public Instant getCreated() {
		return created;
	}

	public void setCreated(Instant created) {
		this.created = created;
	}

	public Instant getUpdated() {
		return updated;
	}

	public void setUpdated(Instant updated) {
		this.updated = updated;
	}

}

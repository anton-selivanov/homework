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
 * A creation in the 5-table model (see {@code docs/DATA_MODEL.md} §4.2) — *atomic* (post,
 * question, answer) *or* composed (subject, quiz, book, course); the difference is a
 * {@code kinds} value, not a table.
 *
 * <p>
 * The row carries: {@code kinds} (JSONB list — how it can be used/parsed), {@code name}
 * (heading/title — required for some kinds, optional in general), {@code body} (the
 * words; null for pure-file products), {@code authors} (JSONB list of person refs; was
 * {@code author_id}), {@code subjects} (JSONB list of product refs; was
 * {@code subject_id}), {@code references} (JSONB: {@code members} / body links /
 * {@code media} — the product→media edge, D27), {@code specs} (JSONB: the kind-specific
 * flesh, governed by productkinds — {@code com.homework.productkinds}).
 *
 * <p>
 * Requiredness (kinds/authors/subjects ≥ 1) and per-kind field rules are enforced by the
 * backend validators (D22), not by the DB.
 *
 * <p>
 * {@code references} is a reserved PostgreSQL keyword, so the column is created and
 * queried with quotes.
 */
@Entity
@Table(name = "product")
@EntityListeners(AuditingEntityListener.class)
public class Product {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	/**
	 * {@code ["post"], ["question"], ["quiz"], ["post","lesson"], ...} — the list of
	 * kinds (required, ≥ 1 — enforced by the backend validators).
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "JSONB")
	private String kinds;

	/** Heading / title (required for some kinds, optional in general). */
	@Column(name = "name", columnDefinition = "TEXT")
	private String name;

	/** The creation (the words); null for pure-file products. */
	@Column(name = "body", columnDefinition = "TEXT")
	private String body;

	/** {@code [person ids]} — who made it (required, ≥ 1 — enforced by the backend). */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "JSONB")
	private String authors;

	/**
	 * {@code [product ids]} — filed under subject(s) (required, ≥ 1 — enforced by the
	 * backend).
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "JSONB")
	private String subjects;

	/**
	 * {@code {members?: [{id, order}], links?: [...], media?: [ids]}} — composition
	 * (quiz/book/course members), loose body links, and the product→media edge (D27).
	 * Quoted ({@code [references]}): {@code references} is a reserved PostgreSQL keyword.
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(name = "[references]", columnDefinition = "JSONB")
	private String references;

	/**
	 * The kind-specific flesh, governed by productkinds (see
	 * {@code com.homework.productkinds}).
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

	public String getBody() {
		return body;
	}

	public void setBody(String body) {
		this.body = body;
	}

	public String getAuthors() {
		return authors;
	}

	public void setAuthors(String authors) {
		this.authors = authors;
	}

	public String getSubjects() {
		return subjects;
	}

	public void setSubjects(String subjects) {
		this.subjects = subjects;
	}

	public String getReferences() {
		return references;
	}

	public void setReferences(String references) {
		this.references = references;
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

package com.homework.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

/**
 * An actor in the 5-table model (see {@code docs/DATA_MODEL.md} §4.1).
 *
 * <p>
 * The single account source (the in-memory {@link com.homework.carrier.User} shape is its
 * materialized view): {@code name} (JSONB) carries the sign-in handle and display names;
 * {@code password} (JSONB) is the credential section (algorithm, hash, reset token);
 * {@code permissions} (JSONB) holds the access role the enforcer reads; {@code roles}
 * (JSONB) lists social/workflow hats.
 */
@Entity
@Table(name = "person")
@EntityListeners(AuditingEntityListener.class)
public class Person {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/**
	 * {@code {login, official?, nick?}} — the sign-in handle + display names.
	 * {@code login} is unique via the expression index {@code idx_person_login}. Fetched
	 * eagerly: the auth filter materializes the identity outside a transaction (step
	 * 4.1), so the sections must not be lazy.
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "JSONB")
	private String name;

	/**
	 * {@code {algorithm, hash, prevHashes?, resetToken?, resetTokenExpiry?}} — the
	 * credential section (was {@code password_hash} + {@code resetToken} +
	 * {@code resetTokenExpiry}).
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "JSONB")
	private String password;

	/**
	 * {@code {role: "admin"|"editor"|"reader", active?: boolean, parent?: boolean}} — the
	 * access grant the enforcer reads (was {@code user.role} + {@code user.active} +
	 * {@code user.parent}).
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false, columnDefinition = "JSONB")
	private String permissions;

	/**
	 * Social/workflow roles: {@code ["teacher", "referee", ...]} — the open list of hats
	 * a person wears. (The {@code parent} flag is an access concern and lives in
	 * {@code permissions}.)
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "JSONB")
	private String roles;

	/**
	 * Reachability: {@code {email?, phone?, ...}} (was {@code user.email}).
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "JSONB")
	private String contacts;

	/**
	 * Personal UI settings (theme, layout, …) — carried over from {@code user.settings}.
	 */
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "JSONB")
	private String settings;

	/** Account creation time (auto-set on first insert). */
	@CreatedDate
	@Column(name = "registered", nullable = false, updatable = false)
	private Instant registered;

	/** Last modification time. */
	@LastModifiedDate
	@Column(nullable = false)
	private Instant updated;

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getPassword() {
		return password;
	}

	public void setPassword(String password) {
		this.password = password;
	}

	public String getPermissions() {
		return permissions;
	}

	public void setPermissions(String permissions) {
		this.permissions = permissions;
	}

	public String getRoles() {
		return roles;
	}

	public void setRoles(String roles) {
		this.roles = roles;
	}

	public String getContacts() {
		return contacts;
	}

	public void setContacts(String contacts) {
		this.contacts = contacts;
	}

	public String getSettings() {
		return settings;
	}

	public void setSettings(String settings) {
		this.settings = settings;
	}

	public Instant getRegistered() {
		return registered;
	}

	public void setRegistered(Instant registered) {
		this.registered = registered;
	}

	public Instant getUpdated() {
		return updated;
	}

	public void setUpdated(Instant updated) {
		this.updated = updated;
	}

}

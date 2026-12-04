package com.homework.security;

/**
 * SpEL constants for the role-based authorization rules, shared by every
 * {@code @PreAuthorize} expression so the policy matrix lives in one place (see the
 * access-control matrix in the root AGENTS.md).
 *
 * <p>
 * Matrix: READER is read-only; EDITOR may additionally create/edit content; ADMIN
 * additionally reaches the admin endpoints.
 *
 * <p>
 * These strings are a <em>projection</em> of the role hierarchy, not an independent
 * definition of it: the canonical ordering (ADMIN &gt; EDITOR &gt; READER, and the
 * {@code isStaff()} boundary) lives on {@code com.homework.carrier.Role} (and its
 * {@code permissions.rank()}). Change the hierarchy on the enum and mirror it here and in
 * {@link ErrandSeal} — the three agree by convention, not by code.
 */
public final class RolePolicy {

	/** Write access to content: ADMIN or EDITOR. */
	public static final String CAN_WRITE = "hasAnyRole('ADMIN','EDITOR')";

	/** Admin-only access (e.g. the admin password reset). */
	public static final String ADMIN_ONLY = "hasRole('ADMIN')";

	private RolePolicy() {
	}

}

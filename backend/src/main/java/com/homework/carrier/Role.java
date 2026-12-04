package com.homework.carrier;

/**
 * Application roles, ordered from least to most privileged. Stored in the database as the
 * enum name (e.g. {@code "EDITOR"}) and exposed to the client as the same uppercase
 * string.
 */
public enum Role {

	READER, EDITOR, ADMIN;

	/**
	 * Whether this role is "staff" — authorized to author content, i.e. {@link #EDITOR}
	 * or {@link #ADMIN}. The Java-side companion to {@code RolePolicy.CAN_WRITE}; keep
	 * the two in sync.
	 */
	public boolean isStaff() {
		return this == EDITOR || this == ADMIN;
	}

}

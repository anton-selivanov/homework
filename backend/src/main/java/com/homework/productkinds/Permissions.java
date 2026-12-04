package com.homework.productkinds;

import java.util.Map;
import java.util.Set;

/**
 * A shared permission matrix: which minimum role may perform each action on a kind (D35 —
 * permissions stay a governed section; the shape may grow later into an RBAC matrix).
 */
public final class Permissions {

	/** The standard action vocabulary (more may be added as kinds stabilize). */
	public static final Set<String> ACTIONS = Set.of("create", "edit", "view", "respond");

	private final Map<String, String> actionToRole;

	private Permissions(Map<String, String> actionToRole) {
		this.actionToRole = Map.copyOf(actionToRole);
	}

	public static Permissions of(Map<String, String> actionToRole) {
		return new Permissions(actionToRole);
	}

	/** The minimum role required for an action; null when the action is not declared. */
	public String requiredRole(String action) {
		return actionToRole.get(action);
	}

	/**
	 * Whether a holder of {@code role} may perform {@code action} (admin ⊃ editor ⊃
	 * reader).
	 */
	public boolean allows(String role, String action) {
		String required = actionToRole.get(action);
		return required != null && rank(role) >= rank(required);
	}

	private static int rank(String role) {
		return switch (role) {
			case "admin" -> 3;
			case "editor" -> 2;
			case "reader" -> 1;
			default -> 0;
		};
	}

	@Override
	public boolean equals(Object o) {
		return o instanceof Permissions other && actionToRole.equals(other.actionToRole);
	}

	@Override
	public int hashCode() {
		return actionToRole.hashCode();
	}

}

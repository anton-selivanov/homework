package com.homework.security;

import com.homework.carrier.User;
import com.homework.exception.InvalidCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Resolves the authenticated user for the current request.
 *
 * <p>
 * {@link TokenAuthenticationFilter} stores the user entity as the authentication
 * "details"; this class is the single place to read it back in service code.
 */
public final class CurrentUser {

	private CurrentUser() {
	}

	/**
	 * @return the currently authenticated user entity.
	 * @throws InvalidCredentialsException (401) if no user is authenticated.
	 */
	public static User current() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.getDetails() instanceof User user) {
			return user;
		}
		throw new InvalidCredentialsException("No authenticated user in security context");
	}

	/**
	 * @return the current user's id, or {@code null} when not authenticated.
	 */
	public static Long currentId() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.getDetails() instanceof User user) {
			return user.getId();
		}
		return null;
	}

	/**
	 * @return the currently authenticated user entity, or {@code null} when not
	 * authenticated.
	 */
	public static User currentOrNull() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth != null && auth.getDetails() instanceof User user) {
			return user;
		}
		return null;
	}

	/**
	 * @return true when the current user has write access (ADMIN or EDITOR) — the single
	 * home of the "staff" role check in service code (errands are staff-only content).
	 */
	public static boolean isStaff() {
		User me = currentOrNull();
		return me != null && me.getRole() != null && me.getRole().isStaff();
	}

}

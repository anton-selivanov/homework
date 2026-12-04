package com.homework.security;

import com.homework.carrier.Errand;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import org.springframework.security.access.AccessDeniedException;

/**
 * Sealed-errand policy.
 *
 * <p>
 * An errand is <em>sealed</em> to its assignee regardless of kind (SIMPLE, QUIZ, or
 * HABIT): the person the errand is asked of may still <em>do the work</em> — tick off a
 * checklist (SIMPLE), take / retake the quiz (QUIZ), or log a completion (HABIT) — but
 * may not edit the errand itself: change its fields, add or remove checklist items,
 * re-point a quiz pool, or delete it. That would let them alter (or dodge) the very thing
 * they are being asked to do.
 *
 * <p>
 * The owner (who created the errand) and everyone else keep full edit rights; only an
 * assignee who is <em>not</em> the owner is sealed — except that an
 * <strong>ADMIN</strong> is a full editor on <em>every</em> errand: being the assignee
 * does not seal them, so they can edit (or delete) it regardless of who created it or is
 * assigned to it. The policy is otherwise per-errand (assignee vs. owner), not a global
 * role — the same staff account is a full editor on the errands it created but sealed on
 * the ones asked of it.
 *
 * <p>
 * Pure and dependency-free (it reads the errand plus the security context), so it is a
 * static utility in the {@code security} package, alongside {@link CurrentUser} and
 * {@link RolePolicy}. Services call {@link #assertCanEdit(Errand)} at the top of every
 * <em>mutating</em> (edit) path — and never on the work paths (toggle / take / submit /
 * complete); it is a no-op for any user who is not the sealed assignee and throws 403
 * otherwise.
 */
public final class ErrandSeal {

	private ErrandSeal() {
	}

	/**
	 * Whether the current user is sealed on this errand — i.e. they are the assignee of
	 * an errand (any kind) but not its owner.
	 *
	 * <p>
	 * ADMIN is never sealed: admins are full editors on every errand, regardless of
	 * author or assignee.
	 * @param errand the errand under consideration.
	 * @return {@code true} only when the acting user is a sealed assignee.
	 */
	public static boolean isSealed(Errand errand) {
		if (errand == null) {
			return false;
		}
		User me = CurrentUser.currentOrNull();
		if (me == null) {
			return false;
		}
		if (me.getRole() == Role.ADMIN) {
			return false;
		}
		boolean assignee = errand.getAssigneeId() != null && errand.getAssigneeId().equals(me.getId());
		boolean owner = errand.getAuthorId() != null && errand.getAuthorId().equals(me.getId());
		return assignee && !owner;
	}

	/**
	 * Denies a sealed assignee from editing the errand (403); a no-op otherwise.
	 * @param errand the errand being mutated.
	 * @throws AccessDeniedException if the current user is a sealed assignee.
	 */
	public static void assertCanEdit(Errand errand) {
		if (isSealed(errand)) {
			throw new AccessDeniedException(
					"This errand is sealed for you — you can work on it, but not edit or delete it");
		}
	}

}

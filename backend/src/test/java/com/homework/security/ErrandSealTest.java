package com.homework.security;

import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the sealed-errand policy ({@link ErrandSeal}): an errand of <em>any</em> kind
 * is sealed to its assignee (they do the work but can't edit it), but NOT when the
 * assignee is also the owner, for other staff, for an ADMIN (admins are full editors on
 * every errand), or for an unauthenticated caller.
 */
class ErrandSealTest {

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private static void authenticateAs(long id, String role) {
		User user = new User();
		user.setId(id);
		user.setRole(Role.valueOf(role));
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null,
				List.of(new SimpleGrantedAuthority("ROLE_" + role)));
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private static Errand errand(ErrandKind kind, long ownerId, long assigneeId) {
		Errand errand = new Errand();
		errand.setId(UUID.randomUUID());
		errand.setKind(kind);
		errand.setAuthorId(ownerId);
		errand.setAssigneeId(assigneeId);
		return errand;
	}

	@Test
	void sealedForAssigneeWhoIsNotOwner() {
		authenticateAs(9L, "EDITOR");
		assertTrue(ErrandSeal.isSealed(errand(ErrandKind.QUIZ, 7L, 9L)));
	}

	@Test
	void notSealedWhenAssigneeIsAlsoOwner() {
		authenticateAs(7L, "EDITOR");
		assertFalse(ErrandSeal.isSealed(errand(ErrandKind.QUIZ, 7L, 7L)));
	}

	@Test
	void notSealedForOwnerWhoIsNotAssignee() {
		authenticateAs(7L, "EDITOR");
		assertFalse(ErrandSeal.isSealed(errand(ErrandKind.QUIZ, 7L, 9L)));
	}

	@Test
	void notSealedForOtherStaff() {
		authenticateAs(4L, "ADMIN");
		assertFalse(ErrandSeal.isSealed(errand(ErrandKind.QUIZ, 7L, 9L)));
	}

	@Test
	void sealedForSimpleAssigneeToo() {
		authenticateAs(9L, "EDITOR");
		assertTrue(ErrandSeal.isSealed(errand(ErrandKind.SIMPLE, 7L, 9L)));
	}

	@Test
	void sealedForHabitAssigneeToo() {
		authenticateAs(9L, "EDITOR");
		assertTrue(ErrandSeal.isSealed(errand(ErrandKind.HABIT, 7L, 9L)));
	}

	@Test
	void notSealedWhenUnauthenticated() {
		assertFalse(ErrandSeal.isSealed(errand(ErrandKind.QUIZ, 7L, 9L)));
	}

	@Test
	void notSealedForAdminWhoIsTheAssignee() {
		authenticateAs(9L, "ADMIN");
		assertFalse(ErrandSeal.isSealed(errand(ErrandKind.QUIZ, 7L, 9L)));
		assertFalse(ErrandSeal.isSealed(errand(ErrandKind.SIMPLE, 7L, 9L)));
		assertFalse(ErrandSeal.isSealed(errand(ErrandKind.HABIT, 7L, 9L)));
	}

	@Test
	void assertCanEditPassesForAdminWhoIsTheAssignee() {
		authenticateAs(9L, "ADMIN");
		assertDoesNotThrow(() -> ErrandSeal.assertCanEdit(errand(ErrandKind.QUIZ, 7L, 9L)));
	}

	@Test
	void assertCanEditThrowsForSealedAssignee() {
		authenticateAs(9L, "EDITOR");
		assertThrows(AccessDeniedException.class, () -> ErrandSeal.assertCanEdit(errand(ErrandKind.QUIZ, 7L, 9L)));
	}

	@Test
	void assertCanEditPassesForOwner() {
		authenticateAs(7L, "EDITOR");
		assertDoesNotThrow(() -> ErrandSeal.assertCanEdit(errand(ErrandKind.QUIZ, 7L, 9L)));
	}

}

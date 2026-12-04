package com.homework.security;

import com.homework.carrier.Role;
import com.homework.carrier.Subject;
import com.homework.carrier.User;
import com.homework.exception.ResourceNotFoundException;
import com.homework.service.product.ProductSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies the parent/kid visibility rules: kids cannot touch parent subjects (403) and
 * only see the rest; parents and ADMINs see everything.
 */
class SubjectAccessTest {

	private static final UUID PARENT_SUBJECT = UUID.randomUUID();

	private static final UUID KID_SUBJECT = UUID.randomUUID();

	private ProductSource productSource;

	private SubjectAccess access;

	@BeforeEach
	void setUp() {
		productSource = mock(ProductSource.class);
		access = new SubjectAccess(productSource);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private void authenticateAs(boolean parent, Role role) {
		User user = new User();
		user.setId(7L);
		user.setParent(parent);
		user.setRole(role);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private Subject parentSubject() {
		Subject s = new Subject();
		s.setId(PARENT_SUBJECT);
		s.setName("Secret");
		s.setColor("#123456");
		s.setParent(true);
		return s;
	}

	@Test
	void kidCannotAccessParentSubject() {
		authenticateAs(false, Role.EDITOR);
		when(productSource.subjectById(PARENT_SUBJECT)).thenReturn(parentSubject());

		assertThrows(AccessDeniedException.class, () -> access.assertSubjectVisible(PARENT_SUBJECT));
	}

	@Test
	void kidCanAccessRegularSubjectAndNullSubject() {
		authenticateAs(false, Role.EDITOR);
		Subject s = new Subject();
		s.setId(KID_SUBJECT);
		s.setParent(false);
		when(productSource.subjectById(KID_SUBJECT)).thenReturn(s);

		access.assertSubjectVisible(KID_SUBJECT);
		access.assertSubjectVisible(null); // no exception
	}

	@Test
	void kidGets404ForUnknownSubject() {
		authenticateAs(false, Role.READER);
		when(productSource.subjectById(PARENT_SUBJECT))
			.thenThrow(new ResourceNotFoundException("Subject not found with id: 9"));

		assertThrows(ResourceNotFoundException.class, () -> access.assertSubjectVisible(PARENT_SUBJECT));
	}

	@Test
	void parentSeesEverything() {
		authenticateAs(true, Role.EDITOR);
		assertNull(access.visibleSubjectIds());
		access.assertSubjectVisible(PARENT_SUBJECT); // no lookup needed, no exception
	}

	@Test
	void adminSeesEverythingEvenWithoutParentFlag() {
		authenticateAs(false, Role.ADMIN);
		assertNull(access.visibleSubjectIds());
		access.assertSubjectVisible(PARENT_SUBJECT); // no exception
	}

	@Test
	void kidVisibleSubjectIdsExcludeParentSubjects() {
		authenticateAs(false, Role.EDITOR);
		Subject kid = new Subject();
		kid.setId(KID_SUBJECT);
		Subject parent = parentSubject();
		when(productSource.subjects()).thenReturn(List.of(kid, parent));

		assertEquals(Set.of(KID_SUBJECT), access.visibleSubjectIds());
	}

	@Test
	void kidListFilteringKeepsOwnAndSubjectlessItems() {
		authenticateAs(false, Role.EDITOR);
		Subject kid = new Subject();
		kid.setId(KID_SUBJECT);
		Subject parent = parentSubject();
		when(productSource.subjects()).thenReturn(List.of(kid, parent));

		List<Subject> result = access.filterVisible(List.of(kid, parent), Subject::getId);

		assertEquals(List.of(kid), result);
		assertTrue(result.contains(kid));
		assertFalse(result.contains(parent));
	}

	@Test
	void parentListFilteringIsPassThrough() {
		authenticateAs(true, Role.EDITOR);
		List<Subject> all = List.of(parentSubject());

		assertEquals(all, access.filterVisible(all, Subject::getId));
	}

}

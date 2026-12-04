package com.homework.service.errand;

import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Role;
import com.homework.carrier.Subject;
import com.homework.carrier.User;
import com.homework.mapper.ErrandMapper;
import com.homework.service.assignment.ErrandSource;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.security.SubjectAccess;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.subject.SubjectLookup;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Proves the errand LIST respects the parent/kid subject-visibility policy, using the
 * real {@link SubjectAccess} (the service-level tests mock it, so they never exercise the
 * actual filter): a kid editor does not see errands filed under a parent subject, while a
 * parent editor and an ADMIN do.
 */
class ErrandListVisibilityTest {

	private static final UUID KID_SUBJECT_ID = UUID.randomUUID();

	private static final UUID PARENT_SUBJECT_ID = UUID.randomUUID();

	private final UUID errand101 = UUID.randomUUID();

	private final UUID errand102 = UUID.randomUUID();

	private ErrandSource errandSource;

	private ProductSource productSource;

	private ErrandEnricher enricher;

	private ErrandService errandService;

	@BeforeEach
	void setUp() {
		errandSource = mock(ErrandSource.class);
		productSource = mock(ProductSource.class);
		enricher = mock(ErrandEnricher.class);

		SubjectAccess subjectAccess = new SubjectAccess(productSource);
		ErrandLookup lookup = new ErrandLookup(errandSource, subjectAccess);
		errandService = new ErrandService(errandSource, lookup, enricher, mock(ErrandMapper.class),
				mock(PersonRepository.class), new PersonUserMapper(new com.fasterxml.jackson.databind.ObjectMapper()),
				mock(AuditService.class), new SubjectLookup(productSource), mock(ContentModel.class),
				mock(ErrandDeletion.class), mock(ProductWrites.class), productSource, mock(AssignmentWrites.class));

		// One errand under a shared (kid) subject, one under a parent subject.
		when(errandSource.all())
			.thenReturn(List.of(errand(errand101, KID_SUBJECT_ID), errand(errand102, PARENT_SUBJECT_ID)));
		when(productSource.subjects())
			.thenReturn(List.of(subject(KID_SUBJECT_ID, false), subject(PARENT_SUBJECT_ID, true)));
		when(enricher.enrich(any())).thenReturn(List.of());
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void kidEditorCannotSeeParentSubjectErrands() {
		authenticateAs(false, Role.EDITOR);

		errandService.list(null, null, null, null);

		assertEquals(Set.of(errand101), filteredErrandIds());
	}

	@Test
	void parentEditorSeesAllErrands() {
		authenticateAs(true, Role.EDITOR);

		errandService.list(null, null, null, null);

		assertEquals(Set.of(errand101, errand102), filteredErrandIds());
	}

	@Test
	void adminSeesAllErrandsEvenWithoutParentFlag() {
		authenticateAs(false, Role.ADMIN);

		errandService.list(null, null, null, null);

		assertEquals(Set.of(errand101, errand102), filteredErrandIds());
	}

	/** Captures the errands handed to the enricher after visibility filtering. */
	private Set<UUID> filteredErrandIds() {
		@SuppressWarnings("unchecked")
		ArgumentCaptor<List<Errand>> captor = ArgumentCaptor.forClass(List.class);
		verify(enricher).enrich(captor.capture());
		return captor.getValue().stream().map(Errand::getId).collect(java.util.stream.Collectors.toSet());
	}

	private Errand errand(UUID id, UUID subjectId) {
		Errand e = new Errand();
		e.setId(id);
		e.setKind(ErrandKind.SIMPLE);
		e.setSubjectId(subjectId);
		e.setAuthorId(7L);
		e.setAssigneeId(7L);
		return e;
	}

	private Subject subject(UUID id, boolean parent) {
		Subject s = new Subject();
		s.setId(id);
		s.setName("subject-" + id);
		s.setColor("#000000");
		s.setParent(parent);
		return s;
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

}

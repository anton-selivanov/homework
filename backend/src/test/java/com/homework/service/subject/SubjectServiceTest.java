package com.homework.service.subject;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditService;

import com.homework.dto.subject.SubjectCreateRequest;
import com.homework.dto.subject.SubjectResponse;
import com.homework.dto.subject.SubjectUpdateRequest;
import com.homework.carrier.Subject;
import com.homework.carrier.User;
import com.homework.exception.ResourceNotFoundException;
import com.homework.mapper.SubjectMapper;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies subject CRUD rules: the 404 contract for unknown ids, the partial-update
 * semantics (blank strings are ignored on update), and that every mutation is audited.
 */
class SubjectServiceTest {

	private static final UUID ID = UUID.randomUUID();

	private static final UUID scienceId = UUID.randomUUID();

	private SubjectMapper subjectMapper;

	private AuditService auditService;

	private SubjectAccess subjectAccess;

	private ProductSource productSource;

	private ProductWrites productWrites;

	private SubjectService service;

	@BeforeEach
	void setUp() {
		subjectMapper = mock(SubjectMapper.class);
		auditService = mock(AuditService.class);
		subjectAccess = mock(SubjectAccess.class);
		when(subjectAccess.filterVisible(anyList(), any())).thenAnswer(inv -> inv.getArgument(0));
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		service = new SubjectService(subjectMapper, auditService, subjectAccess, productSource, productWrites);
		authenticateAs(7L);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private void authenticateAs(long userId) {
		User user = new User();
		user.setId(userId);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private Subject subject() {
		Subject s = new Subject();
		s.setId(ID);
		s.setName("Mathematics");
		s.setColor("#123456");
		return s;
	}

	private SubjectResponse response() {
		return new SubjectResponse(ID, "Mathematics", null, "#123456", 1, false, 0);
	}

	@Test
	void kidCannotReadParentSubject() {
		org.mockito.Mockito.doThrow(new org.springframework.security.access.AccessDeniedException("denied"))
			.when(subjectAccess)
			.assertSubjectVisible(ID);
		when(productSource.subjectById(ID)).thenReturn(subject());

		assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> service.getSubjectById(ID));
	}

	@Test
	void kidCannotCreateParentSubject() {
		SubjectCreateRequest request = new SubjectCreateRequest("X", null, "#123456", null, true);

		assertThrows(org.springframework.security.access.AccessDeniedException.class,
				() -> service.createSubject(request));
	}

	@Test
	void getSubjectByIdReturnsMappedSubject() {
		Subject s = subject();
		when(productSource.subjectById(ID)).thenReturn(s);
		when(productSource.postCountsBySubject()).thenReturn(java.util.Map.of());
		when(subjectMapper.toResponse(s, 0)).thenReturn(response());

		assertEquals(response(), service.getSubjectById(ID));
	}

	@Test
	void getSubjectByIdThrows404WhenMissing() {
		when(productSource.subjectById(ID))
			.thenThrow(new ResourceNotFoundException("Subject not found with id: " + ID));
		assertThrows(ResourceNotFoundException.class, () -> service.getSubjectById(ID));
	}

	@Test
	void searchDelegatesCaseInsensitiveLookup() {
		Subject s = subject();
		when(productSource.subjectsNamed("math")).thenReturn(List.of(s));
		when(productSource.postCountsBySubject()).thenReturn(java.util.Map.of());
		when(subjectMapper.toResponse(s, 0)).thenReturn(response());

		assertEquals(List.of(response()), service.searchSubjects("math"));
	}

	@Test
	void getAllSubjectsIncludesPostCounts() {
		Subject math = subject(); // id = 2
		Subject science = new Subject();
		science.setId(scienceId);
		science.setName("Science");
		when(productSource.subjects()).thenReturn(List.of(math, science));

		// One aggregate entry: 2 posts under subject 2; subject 9 (science) has none.
		when(productSource.postCountsBySubject()).thenReturn(java.util.Map.of(ID, 2L));

		when(subjectMapper.toResponse(math, 2))
			.thenReturn(new SubjectResponse(ID, "Mathematics", null, "#123456", 1, false, 2));
		when(subjectMapper.toResponse(science, 0))
			.thenReturn(new SubjectResponse(scienceId, "Science", null, "#123456", 2, false, 0));

		List<SubjectResponse> result = service.getAllSubjects();

		assertEquals(2, result.get(0).postCount());
		assertEquals(0, result.get(1).postCount());
	}

	@Test
	void createSavesMappedEntity() {
		SubjectCreateRequest request = new SubjectCreateRequest("Physics", "desc", "#abcdef", 2, null);
		Subject s = subject();
		when(productWrites.nextSubjectId()).thenReturn(ID);
		when(subjectMapper.toEntity(request)).thenReturn(s);
		when(subjectMapper.toResponse(s, 0)).thenReturn(response());

		assertEquals(response(), service.createSubject(request));
		verify(productWrites).writeSubject(s);
		verify(auditService).log(eq("SUBJECT_CREATE"),
				eq("Subject created: id=" + ID + " name=\"Mathematics\" parent=false"));
	}

	@Test
	void updateAppliesOnlyProvidedNonBlankFields() {
		Subject existing = subject();
		when(productSource.subjectById(ID)).thenReturn(existing);
		when(productSource.postCountForSubject(ID)).thenReturn(0L);
		when(subjectMapper.toResponse(existing, 0)).thenReturn(response());

		SubjectUpdateRequest request = new SubjectUpdateRequest(" ", null, "#ffffff", null, null);
		service.updateSubject(ID, request);

		// blank name is ignored (partial-update contract)
		assertEquals("Mathematics", existing.getName());
		assertEquals("#ffffff", existing.getColor());
		verify(productWrites).writeSubject(existing);
		verify(auditService).log(eq("SUBJECT_UPDATE"), eq("Subject updated: id=" + ID + " name=\"Mathematics\""));
	}

	@Test
	void updateThrows404WhenMissing() {
		when(productSource.subjectById(ID)).thenThrow(new ResourceNotFoundException("Subject not found with id: 2"));
		SubjectUpdateRequest request = new SubjectUpdateRequest("x", null, null, null, null);
		assertThrows(ResourceNotFoundException.class, () -> service.updateSubject(ID, request));
	}

	@Test
	void deleteThrows404WhenMissing() {
		when(productSource.subjectById(ID)).thenThrow(new ResourceNotFoundException("Subject not found with id: 2"));
		assertThrows(ResourceNotFoundException.class, () -> service.deleteSubject(ID));
		verify(productWrites, never()).deleteSubjectRow(ID);
	}

	@Test
	void deleteRemovesExisting() {
		when(productSource.subjectById(ID)).thenReturn(subject());

		service.deleteSubject(ID);

		verify(productWrites).deleteSubjectRow(ID);
		verify(auditService).log(eq("SUBJECT_DELETE"), eq("Subject deleted: id=" + ID + " name=\"Mathematics\""));
	}

}

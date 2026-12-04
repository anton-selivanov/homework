package com.homework.service.occasion;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.subject.SubjectLookup;

import com.homework.dto.occasion.OccasionCreateRequest;
import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.occasion.OccasionUpdateRequest;
import com.homework.carrier.OccasionRow;
import com.homework.carrier.Subject;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;

import com.homework.service.post.PostMediaService;
import com.homework.service.product.ProductSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the product-primary occasion rules (refactor plan step 6.1, slice 10):
 * partial-update semantics, the 404 contract for unknown ids, the start/end window
 * validation, and that the product write path is the single content writer.
 */
class OccasionServiceTest {

	private static final UUID ID = UUID.randomUUID();

	private final UUID subjectId = UUID.randomUUID();

	private final UUID subject42 = UUID.randomUUID();

	private final UUID subject999 = UUID.randomUUID();

	private static final Instant START = Instant.parse("2026-01-01T10:00:00Z");

	private static final Instant END = Instant.parse("2026-01-01T11:00:00Z");

	private AuditService auditService;

	private SubjectAccess subjectAccess;

	private ContentModel contentIndex;

	private PostMediaService postMediaService;

	private ProductSource productSource;

	private com.homework.service.product.ProductWrites productWrites;

	private OccasionService service;

	@BeforeEach
	void setUp() {
		auditService = mock(AuditService.class);
		subjectAccess = mock(SubjectAccess.class);
		when(subjectAccess.filterVisible(anyList(), any())).thenAnswer(inv -> inv.getArgument(0));
		contentIndex = mock(ContentModel.class);
		postMediaService = mock(PostMediaService.class);
		productSource = mock(ProductSource.class);
		productWrites = mock(com.homework.service.product.ProductWrites.class);
		service = new OccasionService(auditService, new SubjectLookup(productSource), subjectAccess, contentIndex,
				postMediaService, productSource, productWrites);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private void authenticateAs(long userId) {
		User user = new User();
		user.setId(userId);
		SecurityContextHolder.getContext()
			.setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
	}

	private Instant at(String s) {
		return Instant.parse(s);
	}

	/** The carrier the read path returns for the known id. */
	private OccasionRow occasionRow() {
		return new OccasionRow(ID, "Study session", "notes", null, subjectId, START, END, START, END, null, "The hall");
	}

	@Test
	void createRejectsAnInvalidWindow() {
		authenticateAs(7L);
		OccasionCreateRequest request = new OccasionCreateRequest("Study session", null, at("2026-01-01T11:00:00Z"),
				at("2026-01-01T10:00:00Z"), "#ff0000", null, subject42);

		assertThrows(BadRequestException.class, () -> service.createOccasion(request));
		verify(productWrites, never()).writeOccasion(any(OccasionRow.class));
	}

	@Test
	void updateRejectsAnInvalidWindow() {
		authenticateAs(7L);
		when(productSource.occasionById(ID)).thenReturn(occasionRow());
		OccasionUpdateRequest request = new OccasionUpdateRequest(null, null, at("2026-01-02T11:00:00Z"),
				at("2026-01-02T10:00:00Z"), null, null, null);

		assertThrows(BadRequestException.class, () -> service.updateOccasion(ID, request));
		verify(productWrites, never()).writeOccasion(any(OccasionRow.class));
	}

	@Test
	void deleteThrowsWhenMissing() {
		authenticateAs(7L);
		// occasionById carries the legacy 404 contract for a missing id.
		when(productSource.occasionById(ID)).thenThrow(new ResourceNotFoundException("nope"));

		assertThrows(ResourceNotFoundException.class, () -> service.deleteOccasion(ID));
		verify(postMediaService, never()).deleteAllForPost(ID);
		verify(auditService, never()).log(anyString(), anyString());
	}

	@Test
	void deleteRemovesExisting() {
		authenticateAs(7L);
		when(productSource.occasionById(ID)).thenReturn(occasionRow());

		service.deleteOccasion(ID);

		verify(postMediaService).deleteAllForPost(ID);
		// 6.1 slice 17: the product row + map entry is the delete (the legacy base row
		// went with the post drop).
		verify(productWrites).deletePostRow(ID);
		verify(auditService).log(eq("OCCASION_DELETE"), eq("Occasion deleted: id=" + ID + " title=\"Study session\""));
	}

	@Test
	void createOccasionValidatesAndStoresSubjectId() {
		authenticateAs(7L);
		OccasionCreateRequest request = new OccasionCreateRequest("Study session", null, at("2026-01-01T10:00:00Z"),
				at("2026-01-01T11:00:00Z"), "#ff0000", null, subject42);
		when(productSource.subjectById(subject42)).thenReturn(new Subject());
		// 6.1 slice 17: the occasion's id comes from the post_id_seq sequence.
		when(productWrites.nextPostId()).thenReturn(ID);

		OccasionResponse result = service.createOccasion(request);

		ArgumentCaptor<OccasionRow> captor = ArgumentCaptor.forClass(OccasionRow.class);
		verify(productWrites).writeOccasion(captor.capture());
		OccasionRow row = captor.getValue();
		assertEquals(ID, row.id());
		assertEquals(subject42, row.subjectId());
		assertEquals(at("2026-01-01T10:00:00Z"), row.startAt());
		assertEquals("#ff0000", row.color());
		verify(contentIndex).upsertOccasion(ID, null);
		assertEquals("Study session", result.title());
	}

	@Test
	void createOccasionRejectsUnknownSubject() {
		authenticateAs(7L);
		OccasionCreateRequest request = new OccasionCreateRequest("Study session", null, at("2026-01-01T10:00:00Z"),
				at("2026-01-01T11:00:00Z"), "#ff0000", null, subject999);
		when(productSource.subjectById(subject999))
			.thenThrow(new ResourceNotFoundException("Subject not found with id: 999"));

		assertThrows(ResourceNotFoundException.class, () -> service.createOccasion(request));
		verify(productWrites, never()).writeOccasion(any(OccasionRow.class));
	}

	@Test
	void updateOccasionSetsValidatedSubjectId() {
		authenticateAs(7L);
		when(productSource.occasionById(ID)).thenReturn(occasionRow());
		when(productSource.subjectById(subject42)).thenReturn(new Subject());

		OccasionUpdateRequest request = new OccasionUpdateRequest(null, null, null, null, null, null, subject42);
		service.updateOccasion(ID, request);

		ArgumentCaptor<OccasionRow> captor = ArgumentCaptor.forClass(OccasionRow.class);
		verify(productWrites).writeOccasion(captor.capture());
		assertEquals(subject42, captor.getValue().subjectId(), "the merged row carries the new subject");
		// The subject is looked up by the validation (requireIfPresent) — the color
		// resolution reads the product's subjects() list.
		verify(productSource, atLeastOnce()).subjectById(subject42);
	}

	@Test
	void getOccasionByIdResolvesSubjectColor() {
		authenticateAs(7L);
		OccasionRow row = new OccasionRow(ID, "Study session", "notes", null, subject42, START, END, START, END, null,
				"The hall");
		when(productSource.occasionById(ID)).thenReturn(row);
		Subject subject = new Subject();
		subject.setId(subject42);
		subject.setColor("#123456");
		when(productSource.subjects()).thenReturn(List.of(subject));

		OccasionResponse result = service.getOccasionById(ID);

		assertEquals("#123456", result.color());
	}

	@Test
	void getOccasionByIdKeepsOwnColorWithoutSubject() {
		authenticateAs(7L);
		OccasionRow row = new OccasionRow(ID, "Study session", "notes", null, null, START, END, START, END, "#abcdef",
				null);
		when(productSource.occasionById(ID)).thenReturn(row);

		OccasionResponse result = service.getOccasionById(ID);

		assertEquals("#abcdef", result.color());
	}

}

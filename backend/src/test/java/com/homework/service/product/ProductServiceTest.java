package com.homework.service.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.paging.PagedResponse;
import com.homework.dto.product.ProductResponse;
import com.homework.entity.Product;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.ProductRepository;
import com.homework.security.SubjectAccess;
import com.homework.service.account.UserLookup;
import com.homework.productkinds.ProductTypeRegistry;
import com.homework.util.markdown.CrossLinks.Kind;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The product read API: the list and get stamp each row's {@code legacyId} with its own
 * id (the product UUID <em>is</em> the content id — there is no id bridge), resolve the
 * first author's display name (one batched account lookup; null when the account is
 * gone), filter by kind + subject (the subject id straight into the containment query),
 * validate the kind filter against the registry before any read, 404 a missing product,
 * and apply parent/kid subject visibility to both the list and the by-id reads.
 */
class ProductServiceTest {

	private static final UUID MAPPED_ID = UUID.randomUUID();

	private static final UUID OTHER_ID = UUID.randomUUID();

	private static final UUID subject5 = UUID.randomUUID();

	private static final UUID parentSubject = UUID.randomUUID();

	private static final UUID legacy42 = UUID.randomUUID();

	private final ProductRepository repository = mock(ProductRepository.class);

	private final UserLookup userLookup = mock(UserLookup.class);

	private final SubjectAccess subjectAccess = mock(SubjectAccess.class);

	private final ObjectMapper mapper = new ObjectMapper();

	private final ProductSource productSource = mock(ProductSource.class);

	private final com.homework.service.awareness.comments.CommentReads commentReads = mock(
			com.homework.service.awareness.comments.CommentReads.class);

	private final ProductService service = new ProductService(repository, userLookup, subjectAccess, mapper,
			productSource, commentReads);

	/**
	 * The kind filter is validated against the product-kinds registry — boot it
	 * (idempotent).
	 */
	@BeforeAll
	static void bootKinds() {
		ProductTypeRegistry.boot();
	}

	/**
	 * Unrestricted viewer by default (parent/admin) — the subject-visibility tests stub a
	 * restricted set explicitly. (Mockito would default the Set to <em>empty</em>, which
	 * is the most-restricted viewer — so this stub is required, not defensive.)
	 */
	@BeforeEach
	void unrestrictedViewer() {
		when(subjectAccess.visibleSubjectIds()).thenReturn(null);
	}

	/** A stored row: the quiz kind, one author, one subject, a members reference. */
	private static Product product(UUID id) {
		Product p = new Product();
		p.setId(id);
		p.setKinds("[\"quiz\"]");
		p.setName("bank");
		p.setBody("body");
		p.setAuthors("[1]");
		p.setSubjects("[\"" + UUID.randomUUID() + "\"]");
		p.setReferences("{\"members\":[{\"id\":\"" + UUID.randomUUID() + "\",\"order\":1}]}");
		p.setSpecs("{}");
		p.setCreated(Instant.parse("2026-01-01T00:00:00Z"));
		p.setUpdated(Instant.parse("2026-01-01T00:00:00Z"));
		return p;
	}

	@Test
	void listStampsEachRowWithItsOwnId() {
		Product a = product(MAPPED_ID);
		Product b = product(OTHER_ID);
		when(repository.findAllByOrderByCreatedDesc()).thenReturn(List.of(a, b));

		PagedResponse<ProductResponse> page = service.list(null, null, 0, 10, false);

		verify(repository).findAllByOrderByCreatedDesc();
		assertEquals(2, page.total());
		assertEquals(MAPPED_ID, page.items().get(0).legacyId(), "the row's legacyId is its own id");
		assertEquals(OTHER_ID, page.items().get(1).legacyId());
		assertEquals(MAPPED_ID, page.items().get(0).id());
		assertEquals("bank", page.items().get(0).name());
		assertTrue(page.items().get(0).kinds().contains("quiz"));
		assertTrue(page.items().get(0).references().path("members").isArray());
	}

	@Test
	void listFiltersByKindAndPagesTheResult() {
		Product row = product(MAPPED_ID);
		Product other = product(OTHER_ID);
		when(repository.findByKindContaining("[\"quiz\"]")).thenReturn(List.of(row, other));

		PagedResponse<ProductResponse> page = service.list("quiz", null, 0, 1, false);

		verify(repository).findByKindContaining("[\"quiz\"]");
		assertEquals(1, page.items().size());
		assertEquals(2, page.total());
		assertEquals(true, page.hasMore());
	}

	@Test
	void listRejectsAnUnknownKindBeforeAnyRead() {
		assertThrows(BadRequestException.class, () -> service.list("not-a-kind", null, 0, 10, false));
		verifyNoInteractions(repository);
	}

	@Test
	void listResolvesTheFirstAuthorName() {
		Product row = product(MAPPED_ID); // authors [1]
		when(repository.findAllByOrderByCreatedDesc()).thenReturn(List.of(row));
		when(userLookup.namesFor(List.of(1L))).thenReturn(Map.of(1L, "Carol"));

		PagedResponse<ProductResponse> page = service.list(null, null, 0, 10, false);

		assertEquals(1, page.items().get(0).authors().size(), "the author ids are preserved");
		assertEquals("Carol", page.items().get(0).authorName(), "the first author's name is resolved");
	}

	@Test
	void listAuthorNameDegradesToNullWhenTheAccountIsGone() {
		Product row = product(MAPPED_ID); // authors [1]
		when(repository.findAllByOrderByCreatedDesc()).thenReturn(List.of(row));
		when(userLookup.namesFor(List.of(1L))).thenReturn(Map.of());

		PagedResponse<ProductResponse> page = service.list(null, null, 0, 10, false);

		assertEquals(1, page.items().get(0).authors().size());
		assertNull(page.items().get(0).authorName(), "the id stays, the name degrades to null");
	}

	@Test
	void listFiltersBySubjectIntoTheContainmentQuery() {
		Product row = product(MAPPED_ID);
		when(repository.findByKindContainingAndSubjectContaining("[\"post\"]", "[\"" + subject5 + "\"]"))
			.thenReturn(List.of(row));

		PagedResponse<ProductResponse> page = service.list("post", subject5, 0, 10, false);

		assertEquals(1, page.total());
		assertEquals("bank", page.items().get(0).name());
	}

	@Test
	void aSubjectFilterWithoutAKindFilterIsRejected() {
		assertThrows(BadRequestException.class, () -> service.list(null, subject5, 0, 10, false));
		verifyNoInteractions(repository);
	}

	@Test
	void listPlainExcludesErrandBaseRows() {
		Product base = product(MAPPED_ID);
		base.setKinds("[\"post\"]"); // an errand's post base
		Product plain = product(OTHER_ID);
		plain.setKinds("[\"post\"]");

		when(repository.findByKindContaining("[\"post\"]")).thenReturn(List.of(base, plain));
		when(productSource.errandBaseIds(anyCollection())).thenReturn(Set.of(MAPPED_ID));

		PagedResponse<ProductResponse> page = service.list("post", null, 0, 10, true);

		assertEquals(1, page.total(), "the errand base is excluded from the plain-post surface");
		assertEquals(OTHER_ID, page.items().get(0).id(), "the plain post stays");
	}

	@Test
	void listDefaultKeepsErrandBaseRows() {
		Product base = product(MAPPED_ID);
		base.setKinds("[\"post\"]"); // an errand's post base — the raw read must keep it

		when(repository.findByKindContaining("[\"post\"]")).thenReturn(List.of(base));

		PagedResponse<ProductResponse> page = service.list("post", null, 0, 10, false);

		assertEquals(1, page.total(), "the raw 5-table read keeps the base (the errand pages read it)");
		verifyNoInteractions(productSource);
	}

	@Test
	void getReturnsTheRowWithItsOwnLegacyId() {
		Product row = product(MAPPED_ID);
		when(repository.findById(MAPPED_ID)).thenReturn(Optional.of(row));
		when(userLookup.namesFor(List.of(1L))).thenReturn(Map.of(1L, "Carol"));

		ProductResponse response = service.get(MAPPED_ID);

		assertEquals(MAPPED_ID, response.legacyId(), "the legacyId is the row's own id");
		assertEquals(MAPPED_ID, response.id());
		assertEquals("bank", response.name());
		assertEquals("Carol", response.authorName());
	}

	@Test
	void getIsA404WhenTheProductIsMissing() {
		when(repository.findById(MAPPED_ID)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> service.get(MAPPED_ID));
	}

	@Test
	void listHidesParentSubjectRowsForRestrictedReaders() {
		Product visible = product(UUID.randomUUID());
		visible.setSubjects("[\"" + subject5 + "\"]"); // subject 5 — not a parent
		Product hidden = product(UUID.randomUUID());
		hidden.setSubjects("[\"" + parentSubject + "\"]"); // a parent subject
		Product subjectless = product(UUID.randomUUID());
		subjectless.setSubjects(null);

		when(subjectAccess.visibleSubjectIds()).thenReturn(Set.of(subject5));
		when(repository.findAllByOrderByCreatedDesc()).thenReturn(List.of(visible, hidden, subjectless));

		PagedResponse<ProductResponse> page = service.list(null, null, 0, 10, false);

		assertEquals(2, page.total(), "the parent-subject row is hidden; the other two pass");
		assertEquals(List.of(visible.getId(), subjectless.getId()),
				page.items().stream().map(ProductResponse::id).toList());
	}

	@Test
	void getDeniesAHiddenSubjectForRestrictedReaders() {
		Product row = product(MAPPED_ID);
		row.setSubjects("[\"" + parentSubject + "\"]");

		when(repository.findById(MAPPED_ID)).thenReturn(Optional.of(row));
		doThrow(new AccessDeniedException("Access to parent subject denied: " + parentSubject)).when(subjectAccess)
			.assertSubjectVisible(parentSubject);

		assertThrows(AccessDeniedException.class, () -> service.get(MAPPED_ID));
	}

	@Test
	void getAllowsAVisibleSubjectForRestrictedReaders() {
		Product row = product(MAPPED_ID);
		row.setSubjects("[\"" + subject5 + "\"]");

		when(subjectAccess.visibleSubjectIds()).thenReturn(Set.of(subject5));
		when(repository.findById(MAPPED_ID)).thenReturn(Optional.of(row));
		when(userLookup.namesFor(List.of(1L))).thenReturn(Map.of());

		ProductResponse response = service.get(MAPPED_ID);

		assertEquals(MAPPED_ID, response.legacyId());
		verify(subjectAccess).assertSubjectVisible(subject5);
	}

	@Test
	void getLeavesASubjectlessRowUnrestricted() {
		Product row = product(MAPPED_ID);
		row.setSubjects(null);

		when(repository.findById(MAPPED_ID)).thenReturn(Optional.of(row));
		when(userLookup.namesFor(List.of(1L))).thenReturn(Map.of(1L, "Carol"));

		ProductResponse response = service.get(MAPPED_ID);

		assertEquals("Carol", response.authorName());
		verify(subjectAccess, never()).assertSubjectVisible(any(UUID.class));
	}

	// ------------------------------------------------------------------
	// by-id (the detail/edit pages' fetch)
	// ------------------------------------------------------------------

	@Test
	void getByKindAndIdResolvesTheRow() {
		Product row = product(legacy42);
		row.setKinds("[\"occasion\"]");
		when(repository.findById(legacy42)).thenReturn(Optional.of(row));
		when(userLookup.namesFor(List.of(1L))).thenReturn(Map.of(1L, "Carol"));

		ProductResponse response = service.getByKindAndId("occasion", legacy42);

		assertEquals(legacy42, response.id());
		assertEquals(legacy42, response.legacyId(), "the legacyId is the id the read came in on");
		assertEquals("Carol", response.authorName());
	}

	@Test
	void getByKindAndIdIs404WhenTheRowIsMissing() {
		when(repository.findById(legacy42)).thenReturn(Optional.empty());

		assertThrows(ResourceNotFoundException.class, () -> service.getByKindAndId("occasion", legacy42));
	}

	@Test
	void getByKindAndIdIs404WhenTheRowLacksTheKind() {
		// a plain post's id asked as an occasion
		Product row = product(MAPPED_ID); // kinds ["quiz"]
		when(repository.findById(MAPPED_ID)).thenReturn(Optional.of(row));

		assertThrows(ResourceNotFoundException.class, () -> service.getByKindAndId("occasion", MAPPED_ID));
		verifyNoInteractions(userLookup);
	}

	@Test
	void getByKindAndIdRejectsAnUnknownKindBeforeAnyRead() {
		assertThrows(BadRequestException.class, () -> service.getByKindAndId("not-a-kind", legacy42));
		verifyNoInteractions(repository);
	}

	@Test
	void getByKindAndIdDeniesAHiddenSubjectForRestrictedReaders() {
		Product row = product(legacy42);
		row.setKinds("[\"occasion\"]");
		row.setSubjects("[\"" + parentSubject + "\"]");

		when(repository.findById(legacy42)).thenReturn(Optional.of(row));
		doThrow(new AccessDeniedException("Access to parent subject denied: " + parentSubject)).when(subjectAccess)
			.assertSubjectVisible(parentSubject);

		assertThrows(AccessDeniedException.class, () -> service.getByKindAndId("occasion", legacy42));
	}

	// ------------------------------------------------------------------
	// comments for a parent (the comment section's read)
	// ------------------------------------------------------------------

	@Test
	void commentsReturnTheParentCommentsAndTheirRepliesOldestFirst() {
		Product top = comment(UUID.randomUUID(), "[Re](/posts/" + legacy42 + ")\n\nGreat question!",
				"2026-01-01T09:00:00Z");
		Product reply = comment(UUID.randomUUID(), "[Re](/posts/" + top.getId() + ")\n\nNice reply",
				"2026-01-01T10:00:00Z");
		Product nested = comment(UUID.randomUUID(), "[Re](/posts/" + reply.getId() + ")\n\nAnd again",
				"2026-01-01T11:00:00Z");

		// The shared comment core returns the parent's comments plus their nested
		// replies (the expansion lives in the index, the order oldest-first).
		when(commentReads.commentsFor(Kind.POST, legacy42)).thenReturn(List.of(top, reply, nested));

		PagedResponse<ProductResponse> page = service.listComments("post", legacy42, 0, 10);

		assertEquals(3, page.total(), "the parent's comments + their nested replies");
		assertEquals(List.of(top.getId(), reply.getId(), nested.getId()),
				page.items().stream().map(ProductResponse::id).toList(), "oldest first, the legacy order");
	}

	@Test
	void aCommentOnAnErrandWithTheSameIdIsNotAReply() {
		Product top = comment(UUID.randomUUID(), "[Re](/posts/" + legacy42 + ")\n\nhi", "2026-01-01T09:00:00Z");
		Product reply = comment(UUID.randomUUID(), "[Re](/posts/" + top.getId() + ")\n\nreply", "2026-01-01T10:00:00Z");
		Product errandComment = comment(UUID.randomUUID(), "on the errand", "2026-01-01T11:00:00Z");

		// The shared core files the errand-targeted comment under (ERRAND, top), not
		// (POST, …), so the POST-parent expansion never reaches it — only top and its
		// post reply.
		when(commentReads.commentsFor(Kind.POST, legacy42)).thenReturn(List.of(top, reply));

		PagedResponse<ProductResponse> page = service.listComments("post", legacy42, 0, 10);

		assertEquals(2, page.total(), "the errand-targeted comment is a comment of a different parent");
		assertEquals(List.of(top.getId(), reply.getId()), page.items().stream().map(ProductResponse::id).toList());
	}

	@Test
	void commentsRejectAMissingOrUnknownParentKindBeforeAnyRead() {
		assertThrows(BadRequestException.class, () -> service.listComments(null, legacy42, 0, 10));
		assertThrows(BadRequestException.class, () -> service.listComments("question", legacy42, 0, 10));
		verifyNoInteractions(repository);
	}

	@Test
	void commentsAreEmptyWhenTheParentHasNone() {
		// commentsFor(POST, legacy42) defaults to empty — no comments, no row read.
		PagedResponse<ProductResponse> page = service.listComments("post", legacy42, 0, 10);

		assertEquals(0, page.total(), "a parent with no comments yields an empty page");
		verifyNoInteractions(repository);
	}

	@Test
	void commentsHideParentSubjectRowsForRestrictedReaders() {
		Product visible = comment(UUID.randomUUID(), "[Re](/posts/" + legacy42 + ")\n\nhi", "2026-01-01T09:00:00Z");
		visible.setSubjects("[\"" + subject5 + "\"]");
		Product hidden = comment(UUID.randomUUID(), "[Re](/posts/" + legacy42 + ")\n\nalso", "2026-01-01T10:00:00Z");
		hidden.setSubjects("[\"" + parentSubject + "\"]");

		when(subjectAccess.visibleSubjectIds()).thenReturn(Set.of(subject5));
		when(commentReads.commentsFor(Kind.POST, legacy42)).thenReturn(List.of(visible, hidden));

		PagedResponse<ProductResponse> page = service.listComments("post", legacy42, 0, 10);

		assertEquals(1, page.total(), "the comment filed under a parent subject is hidden");
		assertEquals(visible.getId(), page.items().get(0).id());
	}

	@Test
	void commentsPageTheResult() {
		Product a = comment(UUID.randomUUID(), "[Re](/posts/" + legacy42 + ")\n\none", "2026-01-01T09:00:00Z");
		Product b = comment(UUID.randomUUID(), "[Re](/posts/" + legacy42 + ")\n\ntwo", "2026-01-01T10:00:00Z");
		when(commentReads.commentsFor(Kind.POST, legacy42)).thenReturn(List.of(a, b));

		PagedResponse<ProductResponse> page = service.listComments("post", legacy42, 1, 1);

		assertEquals(2, page.total());
		assertEquals(1, page.items().size());
		assertEquals(false, page.hasMore(), "the second page of two is the last");
		assertEquals(b.getId(), page.items().get(0).id(), "page 2 carries the second (newer) comment");
	}

	/**
	 * A stored post row with the given body and created timestamp (the default
	 * kind/subject).
	 */
	private static Product comment(UUID id, String body, String created) {
		Product p = product(id);
		p.setKinds("[\"post\"]");
		p.setBody(body);
		Instant at = Instant.parse(created);
		p.setCreated(at);
		p.setUpdated(at);
		return p;
	}

}

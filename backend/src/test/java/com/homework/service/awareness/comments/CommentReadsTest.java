package com.homework.service.awareness.comments;

import com.homework.entity.Product;
import com.homework.service.product.PostSource;
import com.homework.util.markdown.CrossLinks.Kind;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The shared comment-thread read core: the reply-graph expansion (delegated to the
 * index), the one batched fetch through the read source, and the oldest-first order — the
 * logic the two comment surfaces (PostService / ProductService) reuse.
 */
class CommentReadsTest {

	private final CommentIndex commentIndex = mock(CommentIndex.class);

	private final PostSource postSource = mock(PostSource.class);

	private final CommentReads commentReads = new CommentReads(commentIndex, postSource);

	private final UUID parent = UUID.randomUUID();

	@Test
	void commentIdsDelegateToTheIndexExpansion() {
		Set<UUID> ids = Set.of(UUID.randomUUID(), UUID.randomUUID());
		when(commentIndex.expandedIds(Kind.POST, parent)).thenReturn(ids);

		assertEquals(ids, commentReads.commentIds(Kind.POST, parent));
	}

	@Test
	void commentsForFetchInOneBatchAndSortOldestFirst() {
		Product top = product(UUID.randomUUID(), "2026-01-01T09:00:00Z");
		Product reply = product(UUID.randomUUID(), "2026-01-01T10:00:00Z");
		Product nested = product(UUID.randomUUID(), "2026-01-01T11:00:00Z");
		when(commentIndex.expandedIds(Kind.POST, parent))
			.thenReturn(Set.of(top.getId(), reply.getId(), nested.getId()));
		// the repository orders newest first — the core re-sorts to oldest first
		when(postSource.rawByIds(Set.of(top.getId(), reply.getId(), nested.getId())))
			.thenReturn(List.of(nested, reply, top));

		List<Product> comments = commentReads.commentsFor(Kind.POST, parent);

		assertEquals(List.of(top, reply, nested), comments, "oldest first, one batched fetch");
	}

	@Test
	void commentsForIsEmptyWithoutReadingAnyRows() {
		when(commentIndex.expandedIds(Kind.POST, parent)).thenReturn(Set.of());

		assertTrue(commentReads.commentsFor(Kind.POST, parent).isEmpty());
		verify(postSource, never()).rawByIds(Set.of());
	}

	private static Product product(UUID id, String created) {
		Product p = new Product();
		p.setId(id);
		Instant at = Instant.parse(created);
		p.setCreated(at);
		p.setUpdated(at);
		return p;
	}

}

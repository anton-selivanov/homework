package com.homework.service.awareness.comments;

import com.homework.carrier.Post;
import com.homework.service.product.ProductSource;
import com.homework.util.markdown.CrossLinks.Kind;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies the comment index: upsert/remove deltas, comment lookups per parent, the lazy
 * initial build from the database, and the after-commit / rollback transaction behaviour
 * (deltas must not be applied until the transaction commits).
 */
class CommentIndexTest {

	private ProductSource productSource;

	private CommentIndex index;

	@BeforeEach
	void setUp() {
		productSource = mock(ProductSource.class);
		when(productSource.plainPosts()).thenReturn(List.of());
		index = new CommentIndex(productSource);
	}

	private static Post post(UUID id, String content) {
		Post p = new Post();
		p.setId(id);
		p.setContent(content);
		return p;
	}

	@Test
	void upsertAddsCommentForPostParent() {
		UUID comment = UUID.randomUUID();
		UUID post = UUID.randomUUID();
		// Build the cache first (as in production: first read, then deltas).
		assertFalse(index.isComment(comment));

		index.upsert(comment, "[Re](/posts/" + post + ")");

		assertTrue(index.isComment(comment));
		assertNotNull(index.targetOf(comment));
		assertEquals(post, index.targetOf(comment).id());
		assertEquals(List.of(comment), index.commentsOf(Kind.POST, post));
		assertEquals(1, index.commentCount(Kind.POST, post));
	}

	@Test
	void upsertAddsCommentForErrandParent() {
		UUID comment = UUID.randomUUID();
		UUID errand = UUID.randomUUID();
		assertFalse(index.isComment(comment));

		index.upsert(comment, "[Re](/errands/" + errand + ")");

		assertTrue(index.isComment(comment));
		assertEquals(List.of(comment), index.commentsOf(Kind.ERRAND, errand));
	}

	@Test
	void upsertAddsCommentForOccasionParent() {
		UUID comment = UUID.randomUUID();
		UUID occasion = UUID.randomUUID();
		assertFalse(index.isComment(comment));

		index.upsert(comment, "[Re](/schedule/occasion?occasionId=" + occasion + ")");

		assertTrue(index.isComment(comment));
		assertEquals(List.of(comment), index.commentsOf(Kind.OCCASION, occasion));
	}

	@Test
	void upsertNonCommentIsIgnored() {
		UUID comment = UUID.randomUUID();
		assertFalse(index.isComment(comment));

		index.upsert(comment, "regular post content");

		assertFalse(index.isComment(comment));
	}

	@Test
	void removeClearsComment() {
		UUID comment = UUID.randomUUID();
		UUID post = UUID.randomUUID();
		Post c = post(comment, "[Re](/posts/" + post + ")");
		when(productSource.plainPosts()).thenReturn(List.of(c));
		assertTrue(index.isComment(comment));

		index.remove(comment);
		assertFalse(index.isComment(comment));
		assertEquals(0, index.commentCount(Kind.POST, post));
	}

	@Test
	void upsertReplacesPreviousTarget() {
		UUID comment = UUID.randomUUID();
		UUID post = UUID.randomUUID();
		UUID errand = UUID.randomUUID();
		Post c = post(comment, "[Re](/posts/" + post + ")");
		when(productSource.plainPosts()).thenReturn(List.of(c));
		assertEquals(List.of(comment), index.commentsOf(Kind.POST, post));

		// Re-point to a different parent.
		index.upsert(comment, "[Re](/errands/" + errand + ")");
		assertEquals(0, index.commentCount(Kind.POST, post));
		assertEquals(List.of(comment), index.commentsOf(Kind.ERRAND, errand));
	}

	@Test
	void multipleCommentsSameParent() {
		UUID post = UUID.randomUUID();
		assertFalse(index.isComment(UUID.randomUUID()));
		index.upsert(UUID.randomUUID(), "[Re](/posts/" + post + ")");
		index.upsert(UUID.randomUUID(), "[Re](/posts/" + post + ")");
		index.upsert(UUID.randomUUID(), "[Re](/posts/" + post + ")");

		assertEquals(3, index.commentCount(Kind.POST, post));
	}

	@Test
	void expandedIdsIncludesNestedReplies() {
		UUID post = UUID.randomUUID();
		UUID top = UUID.randomUUID();
		UUID reply = UUID.randomUUID();
		UUID nested = UUID.randomUUID();
		// top comments the post; reply comments top; nested comments reply.
		Post c1 = post(top, "[Re](/posts/" + post + ")");
		Post c2 = post(reply, "[Re](/posts/" + top + ")");
		Post c3 = post(nested, "[Re](/posts/" + reply + ")");
		when(productSource.plainPosts()).thenReturn(List.of(c1, c2, c3));

		assertEquals(Set.of(top, reply, nested), index.expandedIds(Kind.POST, post),
				"the parent's comments plus their nested replies");
		assertTrue(index.expandedIds(Kind.POST, null).isEmpty(), "a null parent yields an empty set");
	}

	@Test
	void expandedIdsExcludesCommentsFiledOnOtherParents() {
		UUID post = UUID.randomUUID();
		UUID top = UUID.randomUUID();
		UUID reply = UUID.randomUUID();
		UUID errandComment = UUID.randomUUID();
		Post c1 = post(top, "[Re](/posts/" + post + ")");
		Post c2 = post(reply, "[Re](/posts/" + top + ")");
		// a comment on the errand that happens to share the post's id must not leak in.
		Post c3 = post(errandComment, "[Re](/errands/" + post + ")");
		when(productSource.plainPosts()).thenReturn(List.of(c1, c2, c3));

		assertEquals(Set.of(top, reply), index.expandedIds(Kind.POST, post),
				"only the post-parent comments and their replies");
	}

	@Test
	void initialBuildPicksUpCommentsFromDb() {
		UUID post = UUID.randomUUID();
		UUID errand = UUID.randomUUID();
		UUID plain = UUID.randomUUID();
		UUID c1Id = UUID.randomUUID();
		UUID c2Id = UUID.randomUUID();
		Post c1 = post(c1Id, "[Re](/posts/" + post + ")\n\nreply");
		Post c2 = post(c2Id, "[Re](/errands/" + errand + ")");
		Post normal = post(plain, "just a post");
		when(productSource.plainPosts()).thenReturn(List.of(c1, c2, normal));

		assertTrue(index.isComment(c1Id));
		assertTrue(index.isComment(c2Id));
		assertFalse(index.isComment(plain));
		assertEquals(List.of(c1Id), index.commentsOf(Kind.POST, post));
		assertEquals(List.of(c2Id), index.commentsOf(Kind.ERRAND, errand));
	}

	@AfterEach
	void clearSynchronization() {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void deltasAreAppliedAfterCommit() {
		UUID comment = UUID.randomUUID();
		UUID post = UUID.randomUUID();
		TransactionSynchronizationManager.initSynchronization();
		try {
			// Build the cache first, from a DB state that does not include the new
			// comment.
			assertFalse(index.isComment(comment));

			index.upsert(comment, "[Re](/posts/" + post + ")");

			// Still unapplied while the transaction is "in flight".
			assertFalse(index.isComment(comment));

			List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
			TransactionSynchronizationManager.clearSynchronization();
			syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));

			assertTrue(index.isComment(comment));
			assertEquals(List.of(comment), index.commentsOf(Kind.POST, post));
		}
		finally {
			clearSynchronization();
		}
	}

	@Test
	void rolledBackDeltasNeverTouchTheCache() {
		UUID comment = UUID.randomUUID();
		UUID post = UUID.randomUUID();
		UUID errand = UUID.randomUUID();
		TransactionSynchronizationManager.initSynchronization();
		try {
			// Build the cache with a pre-existing comment first.
			Post existing = post(comment, "[Re](/posts/" + post + ")\n\nreply");
			when(productSource.plainPosts()).thenReturn(List.of(existing));
			assertEquals(List.of(comment), index.commentsOf(Kind.POST, post));

			index.upsert(comment, "[Re](/errands/" + errand + ")");

			List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
			TransactionSynchronizationManager.clearSynchronization();
			syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

			assertEquals(0, index.commentCount(Kind.ERRAND, errand));
			assertEquals(List.of(comment), index.commentsOf(Kind.POST, post));
		}
		finally {
			clearSynchronization();
		}
	}

}

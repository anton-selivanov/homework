package com.homework.service.awareness.references;

import com.homework.carrier.Post;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.product.ProductSource;
import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.util.markdown.CrossLinks.Link;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Mock-based tests for the generic {@link ReferenceIndex}: the two link directions
 * (references-to / references-from), the delta maintenance contract — upsert/remove
 * touching only the one item they describe — and the after-commit / rollback transaction
 * behaviour.
 *
 * <p>
 * Report-specific behaviour (report pins, newest-report ordering, proof links) is covered
 * by {@code com.homework.service.awareness.reports.ReportIndexTest} against the dedicated
 * {@code ReportIndex}.
 */
class ReferenceIndexTest {

	private final ErrandSource errandSource = mock(ErrandSource.class);

	private final ProductSource productSource = mock(ProductSource.class);

	@AfterEach
	void clearSynchronization() {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	private Post post(UUID id, String content, Instant createdAt) {
		Post p = new Post();
		p.setId(id);
		p.setContent(content);
		p.setCreatedAt(createdAt);
		return p;
	}

	private ReferenceIndex freshIndex() {
		return new ReferenceIndex(errandSource, productSource);
	}

	@Test
	void buildsGeneralCrossLinksInBothDirections() {
		ReferenceIndex index = freshIndex();
		UUID notes = UUID.randomUUID();
		UUID errand = UUID.randomUUID();
		UUID otherPost = UUID.randomUUID();
		Post notesPost = post(notes,
				"related to [the errand](/errands/" + errand + ") and [another post](/posts/" + otherPost + ")",
				Instant.parse("2024-01-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(notesPost));

		assertEquals(Set.of(new Link(Kind.ERRAND, errand), new Link(Kind.POST, otherPost)),
				index.referencesFrom(Kind.POST, notes));
		assertEquals(Set.of(new Link(Kind.POST, notes)), index.referencesTo(Kind.ERRAND, errand));
	}

	@Test
	void upsertReplacesTheItemsLinksInBothDirections() {
		ReferenceIndex index = freshIndex();
		UUID notes = UUID.randomUUID();
		UUID errand = UUID.randomUUID();
		UUID occasion = UUID.randomUUID();
		Post notesPost = post(notes, "related to [the errand](/errands/" + errand + ")",
				Instant.parse("2024-01-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(notesPost));
		assertEquals(Set.of(new Link(Kind.ERRAND, errand)), index.referencesFrom(Kind.POST, notes));

		// The post is edited to point at a different target.
		index.upsert(Kind.POST, notes, "now about [the occasion](/schedule/occasion?occasionId=" + occasion + ")");

		assertEquals(Set.of(new Link(Kind.OCCASION, occasion)), index.referencesFrom(Kind.POST, notes));
		assertEquals(Set.of(), index.referencesTo(Kind.ERRAND, errand));
		assertEquals(Set.of(new Link(Kind.POST, notes)), index.referencesTo(Kind.OCCASION, occasion));
	}

	@Test
	void removeScrubsTheItemFromItsTargetsAndBack() {
		ReferenceIndex index = freshIndex();
		UUID notes = UUID.randomUUID();
		UUID errand = UUID.randomUUID();
		Post notesPost = post(notes, "related to [the errand](/errands/" + errand + ")",
				Instant.parse("2024-01-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(notesPost));
		assertEquals(Set.of(new Link(Kind.POST, notes)), index.referencesTo(Kind.ERRAND, errand));
		assertEquals(Set.of(new Link(Kind.ERRAND, errand)), index.referencesFrom(Kind.POST, notes));

		index.remove(Kind.POST, notes);

		assertEquals(Set.of(), index.referencesTo(Kind.ERRAND, errand));
		assertEquals(Set.of(), index.referencesFrom(Kind.POST, notes));
	}

	@Test
	void deltasAreAppliedAfterCommit() {
		TransactionSynchronizationManager.initSynchronization();
		try {
			ReferenceIndex index = freshIndex();
			UUID notes = UUID.randomUUID();
			UUID errand = UUID.randomUUID();
			UUID otherErrand = UUID.randomUUID();
			Post notesPost = post(notes, "links [errand](/errands/" + errand + ")",
					Instant.parse("2024-01-01T00:00:00Z"));
			when(productSource.plainPosts()).thenReturn(List.of(notesPost));
			assertEquals(Set.of(new Link(Kind.ERRAND, errand)), index.referencesFrom(Kind.POST, notes));

			index.upsert(Kind.POST, notes, "links [errand](/errands/" + otherErrand + ")");

			// Still unapplied while the transaction is "in flight".
			assertEquals(Set.of(new Link(Kind.ERRAND, errand)), index.referencesFrom(Kind.POST, notes));

			List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
			TransactionSynchronizationManager.clearSynchronization();
			syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));

			assertEquals(Set.of(new Link(Kind.ERRAND, otherErrand)), index.referencesFrom(Kind.POST, notes));
		}
		finally {
			clearSynchronization();
		}
	}

	@Test
	void rolledBackDeltasNeverTouchTheCache() {
		TransactionSynchronizationManager.initSynchronization();
		try {
			ReferenceIndex index = freshIndex();
			UUID notes = UUID.randomUUID();
			UUID errand = UUID.randomUUID();
			Post notesPost = post(notes, "links [errand](/errands/" + errand + ")",
					Instant.parse("2024-01-01T00:00:00Z"));
			when(productSource.plainPosts()).thenReturn(List.of(notesPost));
			assertTrue(index.referencesFrom(Kind.POST, notes).contains(new Link(Kind.ERRAND, errand)));

			index.upsert(Kind.POST, notes, "plain content, no links");

			List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
			TransactionSynchronizationManager.clearSynchronization();
			syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

			assertEquals(Set.of(new Link(Kind.ERRAND, errand)), index.referencesFrom(Kind.POST, notes));
		}
		finally {
			clearSynchronization();
		}
	}

}

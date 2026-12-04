package com.homework.service.awareness.reports;

import com.homework.carrier.Post;
import com.homework.service.product.ProductSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Mock-based tests for the {@link ReportIndex}: report ownership from the
 * {@link ReportGrammar} marker, newest-report selection, proof-post resolution, the delta
 * maintenance contract (upsert/remove touching only the one report post they describe),
 * and the after-commit / rollback transaction behaviour.
 *
 * <p>
 * The generic "who links to whom" cross-links are covered separately by
 * {@code com.homework.service.awareness.references.ReferenceIndexTest}.
 */
class ReportIndexTest {

	private final ProductSource productSource = mock(ProductSource.class);

	private final UUID postA = UUID.randomUUID();

	private final UUID postB = UUID.randomUUID();

	private final UUID errand5 = UUID.randomUUID();

	private final UUID errand10 = UUID.randomUUID();

	private final UUID errand20 = UUID.randomUUID();

	private final UUID proof7 = UUID.randomUUID();

	private final UUID proof8 = UUID.randomUUID();

	private final UUID proof42 = UUID.randomUUID();

	private final UUID proof99 = UUID.randomUUID();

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

	private ReportIndex freshIndex() {
		return new ReportIndex(productSource);
	}

	@Test
	void resolvesReportOwnershipFromTheMarker() {
		ReportIndex index = freshIndex();
		Post report = post(postA, ReportGrammar.markerFor(errand5) + "\n## body",
				Instant.parse("2024-01-01T00:00:00Z"));
		Post other = post(postB, "an ordinary post", Instant.parse("2024-01-02T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(report, other));

		assertEquals(postA, index.latestReportPostId(errand5));
		assertEquals(errand5, index.reportErrandOf(postA));
		assertTrue(index.isReportPost(postA));
		assertFalse(index.isReportPost(postB));
		assertNull(index.reportErrandOf(postB));
	}

	@Test
	void picksTheNewestReportAndOrdersNewestFirst() {
		ReportIndex index = freshIndex();
		Post older = post(postA, ReportGrammar.markerFor(errand5) + "\nold", Instant.parse("2024-01-01T00:00:00Z"));
		Post newer = post(postB, ReportGrammar.markerFor(errand5) + "\nnew", Instant.parse("2024-02-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(older, newer));

		assertEquals(postB, index.latestReportPostId(errand5));
		assertEquals(List.of(postB, postA), index.reportPostIds(errand5));
	}

	@Test
	void resolvesTheErrandFromAProofPostLink() {
		ReportIndex index = freshIndex();
		Post report = post(postA, ReportGrammar.markerFor(errand5) + "\n\n" + ReportGrammar.proofLinkFor(proof42),
				Instant.parse("2024-01-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(report));

		assertEquals(errand5, index.errandWithProofPost(proof42));
		assertNull(index.errandWithProofPost(proof99));
		assertEquals(Map.of(errand5, proof42), index.latestProofPostIds(List.of(errand5)));
	}

	@Test
	void scopesReportPostIdsToTheGivenErrands() {
		ReportIndex index = freshIndex();
		Post mine = post(postA, ReportGrammar.markerFor(errand10) + "\n", Instant.parse("2024-01-01T00:00:00Z"));
		Post other = post(postB, ReportGrammar.markerFor(errand20) + "\n", Instant.parse("2024-01-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(mine, other));

		assertEquals(Set.of(postA), index.reportPostIdsForErrands(Set.of(errand10)));
		assertEquals(Set.of(postA, postB), index.reportPostIdsForErrands(Set.of(errand10, errand20)));
	}

	@Test
	void upsertTreatsAFreshInsertWithoutCreatedAtAsTheNewestReport() {
		ReportIndex index = freshIndex();
		Post older = post(postA, ReportGrammar.markerFor(errand5) + "\nold", Instant.parse("2024-01-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(older));
		assertEquals(postA, index.latestReportPostId(errand5));

		// A write refreshes the report with a fresh insert: the DB default was never
		// read back, so createdAt is null — it must still win the "newest" race.
		index.upsert(postB, null, ReportGrammar.markerFor(errand5) + "\nnew");

		assertEquals(postB, index.latestReportPostId(errand5));
		assertEquals(List.of(postB, postA), index.reportPostIds(errand5));
	}

	@Test
	void upsertOfPlainContentUnpinsAFormerReport() {
		ReportIndex index = freshIndex();
		Post report = post(postA, ReportGrammar.markerFor(errand5) + "\nbody", Instant.parse("2024-01-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(report));
		assertTrue(index.isReportPost(postA));

		// The post is edited into an ordinary one.
		index.upsert(postA, Instant.parse("2024-06-01T00:00:00Z"), "no longer a report");

		assertFalse(index.isReportPost(postA));
		assertNull(index.latestReportPostId(errand5));
	}

	@Test
	void removeDropsTheItemAndFallsBackToTheNextNewestReportInMemory() {
		ReportIndex index = freshIndex();
		Post older = post(postA, ReportGrammar.markerFor(errand5) + "\nold\n" + ReportGrammar.proofLinkFor(proof7),
				Instant.parse("2024-01-01T00:00:00Z"));
		Post newer = post(postB, ReportGrammar.markerFor(errand5) + "\nnew\n" + ReportGrammar.proofLinkFor(proof8),
				Instant.parse("2024-02-01T00:00:00Z"));
		when(productSource.plainPosts()).thenReturn(List.of(older, newer));
		assertEquals(postB, index.latestReportPostId(errand5));
		assertEquals(proof8, index.latestProofPostIds(List.of(errand5)).get(errand5));
		assertEquals(errand5, index.errandWithProofPost(proof8));

		// The newest report post is deleted: the errand's latest + proof fall back to
		// the surviving report — without any database access.
		index.remove(postB);

		assertEquals(postA, index.latestReportPostId(errand5));
		assertEquals(proof7, index.latestProofPostIds(List.of(errand5)).get(errand5));
		assertEquals(errand5, index.errandWithProofPost(proof7));
		assertNull(index.errandWithProofPost(proof8));
		assertFalse(index.isReportPost(postB));
	}

	@Test
	void deltasAreAppliedAfterCommit() {
		TransactionSynchronizationManager.initSynchronization();
		try {
			ReportIndex index = freshIndex();
			Post older = post(postA, ReportGrammar.markerFor(errand5) + "\nold", Instant.parse("2024-01-01T00:00:00Z"));
			when(productSource.plainPosts()).thenReturn(List.of(older));
			assertEquals(postA, index.latestReportPostId(errand5));

			index.upsert(postB, Instant.parse("2024-06-01T00:00:00Z"), ReportGrammar.markerFor(errand5) + "\nnew");

			// Still unapplied while the transaction is "in flight".
			assertEquals(postA, index.latestReportPostId(errand5));

			List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
			TransactionSynchronizationManager.clearSynchronization();
			syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));

			assertEquals(postB, index.latestReportPostId(errand5));
		}
		finally {
			clearSynchronization();
		}
	}

	@Test
	void rolledBackDeltasNeverTouchTheCache() {
		TransactionSynchronizationManager.initSynchronization();
		try {
			ReportIndex index = freshIndex();
			Post report = post(postA, ReportGrammar.markerFor(errand5) + "\nbody",
					Instant.parse("2024-01-01T00:00:00Z"));
			when(productSource.plainPosts()).thenReturn(List.of(report));
			assertTrue(index.isReportPost(postA));

			index.remove(postA);

			List<TransactionSynchronization> syncs = TransactionSynchronizationManager.getSynchronizations();
			TransactionSynchronizationManager.clearSynchronization();
			syncs.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

			assertTrue(index.isReportPost(postA));
			assertEquals(postA, index.latestReportPostId(errand5));
		}
		finally {
			clearSynchronization();
		}
	}

}

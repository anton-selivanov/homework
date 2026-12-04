package com.homework.service.awareness.reports;

import com.homework.carrier.Post;
import com.homework.service.product.ProductSource;
import com.homework.util.AfterCommit;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The in-memory index of the errand auto-report mechanism: which posts are reports, which
 * errand owns each, the newest report per errand, and the proof post each errand's latest
 * report references.
 *
 * <p>
 * Split out of the generic cross-link index so the report mechanism (this index plus
 * {@link ReportGrammar}, {@link ReportRenderer} and {@link ReportService}) lives in one
 * cohesive package, cleanly decoupled from the generic cross-link index (which has no
 * knowledge of reports) and vice-versa.
 *
 * <p>
 * <b>Maintenance — deltas, not rebuilds.</b> The snapshot is loaded from the database
 * exactly once (lazily, on the first read). Afterwards every mutation site that creates,
 * updates or deletes a report post calls {@link #upsert} or {@link #remove} for the one
 * post it changed. A delta is in-memory, O(that post's reports), and needs no old
 * content. Deltas are applied <em>after commit</em>: a rolled-back write never reaches
 * the cache, and the one-time build — which always runs before any delta can land —
 * safely reflects the committed state.
 *
 * <p>
 * Reads and deltas are serialized on this instance's monitor; they are tiny map updates,
 * so contention is negligible at this application's scale.
 *
 * <p>
 * <b>Single process.</b> The cache is in-memory and per-JVM, maintained by in-process
 * deltas; it assumes a single backend instance (the deployment target). Scaling the
 * backend to more than one replica would require cross-instance invalidation.
 */
@Component
public class ReportIndex {

	private final ProductSource productSource;

	private boolean built;

	/** Report posts per errand, newest first (the list head is the latest report). */
	private final Map<UUID, List<PostRef>> reportsByErrand = new HashMap<>();

	/** The errand each report post is pinned to. */
	private final Map<UUID, UUID> reportErrandOf = new HashMap<>();

	/** The proof post referenced by each report post (every one, not just the latest). */
	private final Map<UUID, UUID> proofByReportPost = new HashMap<>();

	/** The proof post of each errand's latest report. */
	private final Map<UUID, UUID> latestProofByErrand = new HashMap<>();

	/** Inverse of {@link #latestProofByErrand}: proof post id → its errand. */
	private final Map<UUID, UUID> errandWithProofPost = new HashMap<>();

	public ReportIndex(ProductSource productSource) {
		this.productSource = productSource;
	}

	/** The newest report post id for an errand, or {@code null} when it has none. */
	public synchronized UUID latestReportPostId(UUID errandId) {
		ensureBuilt();
		List<PostRef> reports = reportsByErrand.get(errandId);
		return reports == null || reports.isEmpty() ? null : reports.get(0).postId();
	}

	/** The newest report post id per errand (errands without a report are omitted). */
	public synchronized Map<UUID, UUID> latestReportPostIds(Collection<UUID> errandIds) {
		Map<UUID, UUID> result = new HashMap<>();
		for (UUID id : orEmpty(errandIds)) {
			UUID postId = latestReportPostId(id);
			if (postId != null) {
				result.put(id, postId);
			}
		}
		return result;
	}

	/**
	 * The proof post id referenced by each errand's latest report (absent ones omitted).
	 */
	public synchronized Map<UUID, UUID> latestProofPostIds(Collection<UUID> errandIds) {
		ensureBuilt();
		Map<UUID, UUID> result = new HashMap<>();
		for (UUID id : orEmpty(errandIds)) {
			UUID proof = latestProofByErrand.get(id);
			if (proof != null) {
				result.put(id, proof);
			}
		}
		return result;
	}

	/** Every report post id belonging to any of the given errands. */
	public synchronized Set<UUID> reportPostIdsForErrands(Collection<UUID> errandIds) {
		ensureBuilt();
		Set<UUID> result = new HashSet<>();
		for (UUID id : orEmpty(errandIds)) {
			List<PostRef> reports = reportsByErrand.get(id);
			if (reports != null) {
				reports.forEach(ref -> result.add(ref.postId()));
			}
		}
		return result;
	}

	/** The report post ids for a single errand, newest first. */
	public synchronized List<UUID> reportPostIds(UUID errandId) {
		ensureBuilt();
		List<PostRef> reports = reportsByErrand.get(errandId);
		return reports == null ? List.of() : reports.stream().map(PostRef::postId).toList();
	}

	/** The errand a report post is pinned to, or {@code null} when it is not a report. */
	public synchronized UUID reportErrandOf(UUID postId) {
		ensureBuilt();
		return reportErrandOf.get(postId);
	}

	/** Whether the post is an errand auto-report (it carries the marker). */
	public synchronized boolean isReportPost(UUID postId) {
		ensureBuilt();
		return reportErrandOf.containsKey(postId);
	}

	/**
	 * The errand whose latest report references the given proof post, or {@code null}.
	 */
	public synchronized UUID errandWithProofPost(UUID proofPostId) {
		ensureBuilt();
		return errandWithProofPost.get(proofPostId);
	}

	/**
	 * Replaces the cached report state of one post: its pin to an errand, its proof link,
	 * and the affected errand's newest-report ordering. Idempotent (remove-then-index for
	 * the same id) and DB-free. {@code createdAt} is used only for newest-report ordering
	 * and may be {@code null} on a fresh insert — such a post then sorts as the newest.
	 * Applied after the current transaction commits; a rolled-back transaction never
	 * touches the cache.
	 */
	public void upsert(UUID id, Instant createdAt, String content) {
		if (id == null) {
			return;
		}
		UUID postId = id;
		AfterCommit.run(() -> applyDelta(postId, createdAt, content, true));
	}

	/**
	 * Drops one post's report state, re-deriving the affected errand's latest report and
	 * proof from the surviving reports (in memory). Same idempotency and transaction
	 * semantics as {@link #upsert}.
	 */
	public void remove(UUID id) {
		if (id == null) {
			return;
		}
		UUID postId = id;
		AfterCommit.run(() -> applyDelta(postId, null, null, false));
	}

	// ------------------------------------------------------------------
	// Internals
	// ------------------------------------------------------------------

	private void applyDelta(UUID id, Instant createdAt, String content, boolean present) {
		synchronized (this) {
			if (!built) {
				// The upcoming build reads the committed state, so it already includes
				// this
				// change — nothing to apply.
				return;
			}
			removeContribution(id);
			if (present) {
				indexContribution(id, createdAt, content);
			}
		}
	}

	/** Removes one post's previously cached report pin. */
	private void removeContribution(UUID id) {
		UUID errandId = reportErrandOf.remove(id);
		proofByReportPost.remove(id);
		if (errandId == null) {
			return;
		}
		List<PostRef> reports = reportsByErrand.get(errandId);
		if (reports != null) {
			reports.removeIf(ref -> ref.postId().equals(id));
			if (reports.isEmpty()) {
				reportsByErrand.remove(errandId);
			}
		}
		recomputeLatestForErrand(errandId);
	}

	/** Indexes one post's fresh report pin (a no-op when it is not a report). */
	private void indexContribution(UUID id, Instant createdAt, String content) {
		UUID errandId = ReportGrammar.reportErrandId(content);
		if (errandId == null) {
			return;
		}
		reportErrandOf.put(id, errandId);
		// A null createdAt means "just inserted" (the DB default was never read back);
		// such a
		// post is by definition the newest one, so it sorts before everything.
		List<PostRef> reports = reportsByErrand.computeIfAbsent(errandId, k -> new ArrayList<>());
		reports.add(new PostRef(id, createdAt != null ? createdAt : Instant.MAX));
		reports.sort(PostRef.NEWEST_FIRST);
		UUID proof = ReportGrammar.proofPostId(content);
		if (proof != null) {
			proofByReportPost.put(id, proof);
		}
		recomputeLatestForErrand(errandId);
	}

	/**
	 * Re-derives an errand's latest report's proof (and the inverse mapping) after a
	 * change.
	 */
	private void recomputeLatestForErrand(UUID errandId) {
		UUID oldProof = latestProofByErrand.get(errandId);
		UUID newProof = null;
		List<PostRef> reports = reportsByErrand.get(errandId);
		if (reports != null && !reports.isEmpty()) {
			newProof = proofByReportPost.get(reports.get(0).postId());
		}
		if (newProof != null) {
			latestProofByErrand.put(errandId, newProof);
			errandWithProofPost.put(newProof, errandId);
		}
		else {
			latestProofByErrand.remove(errandId);
		}
		if (oldProof != null && !oldProof.equals(newProof)
				&& Objects.equals(errandWithProofPost.get(oldProof), errandId)) {
			errandWithProofPost.remove(oldProof);
		}
	}

	/**
	 * The one and only full load: scans every post for the report marker and proof link.
	 * Runs on the first read — always before any delta can have been applied — and
	 * nowhere else.
	 */
	private void ensureBuilt() {
		if (built) {
			return;
		}
		// plainPosts already scopes to plain posts (kind ["post"], errand base rows
		// excluded).
		for (Post post : productSource.plainPosts()) {
			if (post.getId() == null) {
				continue;
			}
			UUID errandId = ReportGrammar.reportErrandId(post.getContent());
			if (errandId == null) {
				continue;
			}
			reportErrandOf.put(post.getId(), errandId);
			// A null created_at (defensive; the column carries a default) sorts as
			// oldest.
			reportsByErrand.computeIfAbsent(errandId, k -> new ArrayList<>())
				.add(new PostRef(post.getId(), post.getCreatedAt() != null ? post.getCreatedAt() : Instant.EPOCH));
			UUID proof = ReportGrammar.proofPostId(post.getContent());
			if (proof != null) {
				proofByReportPost.put(post.getId(), proof);
			}
		}
		reportsByErrand.forEach((errandId, reports) -> {
			reports.sort(PostRef.NEWEST_FIRST);
			recomputeLatestForErrand(errandId);
		});
		built = true;
	}

	private static Collection<UUID> orEmpty(Collection<UUID> collection) {
		return collection == null ? List.of() : collection;
	}

	/** A report post with its creation instant, for newest-first ordering. */
	private record PostRef(UUID postId, Instant createdAt) {

		/** Newest first: createdAt desc, then id desc. */
		static final Comparator<PostRef> NEWEST_FIRST = Comparator
			.comparing((PostRef ref) -> ref.createdAt() != null ? ref.createdAt() : Instant.EPOCH)
			.thenComparing(PostRef::postId)
			.reversed();

	}

}

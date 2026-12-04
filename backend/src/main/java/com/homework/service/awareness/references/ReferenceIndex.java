package com.homework.service.awareness.references;

import com.homework.carrier.Errand;
import com.homework.carrier.OccasionRow;
import com.homework.carrier.Post;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.product.ProductSource;
import com.homework.util.AfterCommit;
import com.homework.util.markdown.CrossLinks;
import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.util.markdown.CrossLinks.Link;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * App-side cache of the <em>generic</em> cross-links that live in the markdown content of
 * posts, errands and occasions — the "who links to whom" graph.
 *
 * <p>
 * Posts, errands and occasions all carry markdown (a post's {@code content}, an errand's
 * or occasion's {@code description}) that users may link to any other item freely (see
 * {@link CrossLinks}). Rather than re-scanning content for the links it needs, this
 * component parses every link once and keeps the result in memory. It is the single
 * authority for "who links to whom". It has <em>no</em> knowledge of errand reports —
 * that mechanism (report pins, newest-report ordering, proof links) lives in the
 * {@code service.awareness.reports} package (see {@code ReportIndex}).
 *
 * <p>
 * <b>Maintenance — deltas, not rebuilds.</b> The snapshot is loaded from the database
 * exactly once (lazily, on the first read). Afterwards every mutation site — a
 * post/errand/occasion create, update or delete, a report refresh, a media self-heal —
 * calls {@link #upsert} or {@link #remove} for the one item it changed. A delta is
 * in-memory, O(links of that item), and needs no old content (the previous state is read
 * from the snapshot itself). Deltas are applied <em>after commit</em>: a rolled-back
 * write never reaches the cache, and the one-time build — which always runs before any
 * delta can land — safely reflects the committed state.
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
public class ReferenceIndex {

	private final ErrandSource errandSource;

	private final ProductSource productSource;

	private boolean built;

	/** The items (kind, id) that reference each (kind, id) target. */
	private final Map<Kind, Map<UUID, Set<Link>>> referencesTo = new EnumMap<>(Kind.class);

	/** The items each (kind, id) references. */
	private final Map<Kind, Map<UUID, Set<Link>>> referencesFrom = new EnumMap<>(Kind.class);

	public ReferenceIndex(ErrandSource errandSource, ProductSource productSource) {
		this.errandSource = errandSource;
		this.productSource = productSource;
	}

	/** The items that reference (kind, id) — the sources of the links pointing at it. */
	public synchronized Set<Link> referencesTo(Kind kind, UUID id) {
		ensureBuilt();
		return linksAt(referencesTo, kind, id);
	}

	/** The items (kind, id) references — the targets of its links. */
	public synchronized Set<Link> referencesFrom(Kind kind, UUID id) {
		ensureBuilt();
		return linksAt(referencesFrom, kind, id);
	}

	/**
	 * Replaces the cached outgoing links of one item of any kind (kept consistent in both
	 * directions). Idempotent (remove-then-index for the same id) and DB-free: the item's
	 * previous state is taken from the snapshot itself, so callers never pass old
	 * content. When the snapshot has not been built yet the delta is skipped — the first
	 * (and only) build then reads the already-committed content, so nothing is lost.
	 *
	 * <p>
	 * Applied after the current transaction commits; a rolled-back transaction never
	 * touches the cache.
	 */
	public void upsert(Kind kind, UUID id, String content) {
		if (id == null) {
			return;
		}
		AfterCommit.run(() -> applyDelta(kind, id, content, true));
	}

	/**
	 * Drops one item of any kind from the cache: its links in both directions. Same
	 * idempotency and transaction semantics as {@link #upsert}.
	 */
	public void remove(Kind kind, UUID id) {
		if (id == null) {
			return;
		}
		AfterCommit.run(() -> applyDelta(kind, id, null, false));
	}

	// ------------------------------------------------------------------
	// Internals
	// ------------------------------------------------------------------

	private void applyDelta(Kind kind, UUID id, String content, boolean present) {
		synchronized (this) {
			if (!built) {
				// The upcoming build reads the committed state, so it already includes
				// this change — nothing to apply.
				return;
			}
			removeContribution(kind, id);
			if (present) {
				indexContribution(kind, id, content);
			}
		}
	}

	/** Removes one item's previously cached state: its links in both directions. */
	private void removeContribution(Kind kind, UUID id) {
		Map<UUID, Set<Link>> from = referencesFrom.get(kind);
		if (from != null) {
			Set<Link> links = from.remove(id);
			if (links != null) {
				for (Link target : links) {
					Map<UUID, Set<Link>> targets = referencesTo.get(target.kind());
					if (targets != null) {
						Set<Link> incoming = targets.get(target.id());
						if (incoming != null) {
							incoming.remove(new Link(kind, id));
						}
					}
				}
			}
		}
	}

	/** Indexes one item's fresh state: its outgoing links in both directions. */
	private void indexContribution(Kind kind, UUID id, String content) {
		Set<Link> links = CrossLinks.links(content);
		if (!links.isEmpty()) {
			referencesFrom.computeIfAbsent(kind, k -> new HashMap<>())
				.computeIfAbsent(id, k -> new HashSet<>())
				.addAll(links);
			for (Link target : links) {
				referencesTo.computeIfAbsent(target.kind(), k -> new HashMap<>())
					.computeIfAbsent(target.id(), k -> new HashSet<>())
					.add(new Link(kind, id));
			}
		}
	}

	/**
	 * The one and only full load: parses every content field once. Runs on the first read
	 * — always before any delta can have been applied — and nowhere else.
	 */
	private void ensureBuilt() {
		if (built) {
			return;
		}
		// plainPosts already scopes to plain posts (kind ["post"], errand base rows
		// excluded).
		for (Post post : productSource.plainPosts()) {
			if (post.getId() != null) {
				indexLinks(Kind.POST, post.getId(), post.getContent());
			}
		}
		for (Errand errand : errandSource.all()) {
			if (errand.getId() != null) {
				indexLinks(Kind.ERRAND, errand.getId(), errand.getContent());
			}
		}
		for (OccasionRow occasion : productSource.occasions()) {
			if (occasion.id() != null) {
				indexLinks(Kind.OCCASION, occasion.id(), occasion.content());
			}
		}
		built = true;
	}

	private void indexLinks(Kind sourceKind, UUID sourceId, String content) {
		Set<Link> links = CrossLinks.links(content);
		if (links.isEmpty()) {
			return;
		}
		referencesFrom.computeIfAbsent(sourceKind, k -> new HashMap<>())
			.computeIfAbsent(sourceId, k -> new HashSet<>())
			.addAll(links);
		for (Link link : links) {
			referencesTo.computeIfAbsent(link.kind(), k -> new HashMap<>())
				.computeIfAbsent(link.id(), k -> new HashSet<>())
				.add(new Link(sourceKind, sourceId));
		}
	}

	private static Set<Link> linksAt(Map<Kind, Map<UUID, Set<Link>>> byKind, Kind kind, UUID id) {
		Map<UUID, Set<Link>> byId = byKind.get(kind);
		return byId == null ? Set.of() : byId.getOrDefault(id, Set.of());
	}

}

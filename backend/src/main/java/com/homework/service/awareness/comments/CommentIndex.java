package com.homework.service.awareness.comments;

import com.homework.carrier.Post;
import com.homework.service.product.ProductSource;
import com.homework.util.AfterCommit;
import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.util.markdown.ReGrammar;
import com.homework.util.markdown.ReGrammar.ReTarget;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The in-memory index of comments: which posts are comments, which entity each comment is
 * attached to, and the set of comments per parent entity.
 *
 * <p>
 * Mirrors {@link com.homework.service.awareness.reports.ReportIndex} — built lazily on
 * first read, then maintained by deltas (applied after commit via {@code AfterCommit}). A
 * delta for one post is O(1) map updates.
 *
 * <p>
 * Reads and deltas are serialized on this instance's monitor.
 *
 * <p>
 * <b>Single process.</b> The cache is in-memory and per-JVM, maintained by in-process
 * deltas; it assumes a single backend instance (the deployment target).
 */
@Component
public class CommentIndex {

	private final ProductSource productSource;

	private boolean built;

	/** postId → its target (null when the post is not a comment). */
	private final Map<UUID, ReTarget> targetOf = new HashMap<>();

	/** (Kind, id) → set of comment post ids pointing at that parent. */
	private final Map<ParentKey, Set<UUID>> commentsByParent = new HashMap<>();

	public CommentIndex(ProductSource productSource) {
		this.productSource = productSource;
	}

	/**
	 * Whether the given post is a comment (has a {@code [Re](...)} link at the start).
	 */
	public synchronized boolean isComment(UUID postId) {
		ensureBuilt();
		return targetOf.containsKey(postId);
	}

	/** The target a comment points at, or {@code null} when the post is not a comment. */
	public synchronized ReTarget targetOf(UUID postId) {
		ensureBuilt();
		return targetOf.get(postId);
	}

	/** The comment post ids attached to the given parent entity. */
	public synchronized List<UUID> commentsOf(Kind kind, UUID id) {
		ensureBuilt();
		Set<UUID> set = commentsByParent.get(new ParentKey(kind, id));
		return set == null ? List.of() : new ArrayList<>(set);
	}

	/** The number of comments on the given parent entity (0 when none). */
	public synchronized int commentCount(Kind kind, UUID id) {
		ensureBuilt();
		Set<UUID> set = commentsByParent.get(new ParentKey(kind, id));
		return set == null ? 0 : set.size();
	}

	/**
	 * All comment post ids attached to the given parent entity, <em>including</em> nested
	 * replies (a reply to a comment is itself a comment whose target is that comment).
	 * The expansion walks the reply graph until stable, so multi-level threads are fully
	 * included. A {@code null} parent yields an empty set.
	 */
	public synchronized Set<UUID> expandedIds(Kind kind, UUID id) {
		ensureBuilt();
		if (id == null) {
			return Set.of();
		}
		Set<UUID> all = new LinkedHashSet<>(commentsOf(kind, id));
		Set<UUID> frontier = new LinkedHashSet<>(all);
		while (!frontier.isEmpty()) {
			Set<UUID> next = new LinkedHashSet<>();
			for (UUID replyTo : frontier) {
				next.addAll(commentsOf(Kind.POST, replyTo));
			}
			next.removeAll(all);
			all.addAll(next);
			frontier = next;
		}
		return all;
	}

	/**
	 * Refreshes the index for one post (create or update). A delta is in-memory and needs
	 * no old content: the post's new content is parsed, and any stale entry is replaced.
	 * Applied <em>after commit</em> — same semantics as the sibling caches
	 * ({@link com.homework.service.awareness.references.ReferenceIndex} and
	 * {@link com.homework.service.awareness.reports.ReportIndex}).
	 */
	public void upsert(UUID postId, String content) {
		AfterCommit.run(() -> upsertBody(postId, content));
	}

	/** Removes a post from the index (applied after commit, like {@link #upsert}). */
	public void remove(UUID postId) {
		AfterCommit.run(() -> removeBody(postId));
	}

	/** Upsert body: drop the post's previous entry, then re-index its fresh content. */
	private void upsertBody(UUID postId, String content) {
		synchronized (this) {
			if (!built) {
				// The upcoming build reads the committed state, so it already includes
				// this change — nothing to apply.
				return;
			}
			ReTarget old = targetOf.remove(postId);
			if (old != null) {
				removeFromParent(old, postId);
			}
			ReTarget target = ReGrammar.reTarget(content);
			if (target != null) {
				targetOf.put(postId, target);
				indexTarget(postId, target);
			}
		}
	}

	/** Remove body: drop the post's entry and its parent linkage. */
	private void removeBody(UUID postId) {
		synchronized (this) {
			if (!built) {
				return;
			}
			ReTarget old = targetOf.remove(postId);
			if (old != null) {
				removeFromParent(old, postId);
			}
		}
	}

	/** Adds one post under its parent key. */
	private void indexTarget(UUID postId, ReTarget target) {
		ParentKey key = new ParentKey(target.kind(), target.id());
		Set<UUID> set = commentsByParent.get(key);
		if (set == null) {
			set = new HashSet<>();
			commentsByParent.put(key, set);
		}
		set.add(postId);
	}

	private void removeFromParent(ReTarget target, UUID postId) {
		ParentKey key = new ParentKey(target.kind(), target.id());
		Set<UUID> set = commentsByParent.get(key);
		if (set != null) {
			set.remove(postId);
			if (set.isEmpty()) {
				commentsByParent.remove(key);
			}
		}
	}

	/**
	 * The one and only full load: scans every post for the {@code [Re](...)} link. Runs
	 * on the first read — always before any delta can have been applied — and nowhere
	 * else.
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
			ReTarget target = ReGrammar.reTarget(post.getContent());
			if (target == null) {
				continue;
			}
			targetOf.put(post.getId(), target);
			commentsByParent.computeIfAbsent(new ParentKey(target.kind(), target.id()), k -> new HashSet<>())
				.add(post.getId());
		}
		built = true;
	}

	/** A stable key for the (Kind, id) pair used in {@link #commentsByParent}. */
	private record ParentKey(Kind kind, UUID id) {

	}

}

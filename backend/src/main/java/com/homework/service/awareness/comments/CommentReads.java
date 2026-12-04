package com.homework.service.awareness.comments;

import com.homework.entity.Product;
import com.homework.service.product.PostSource;
import com.homework.util.markdown.CrossLinks.Kind;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The shared comment-thread read core the two comment surfaces reuse —
 * {@code /api/post?parentKind=…} (via {@code PostService}) and
 * {@code /api/product/comments} (via {@code ProductService}): the reply-graph expansion
 * ({@link CommentIndex#expandedIds} — a reply to a comment is itself a comment), the one
 * batched product fetch, and the oldest-first order. Each surface keeps its own wire
 * shape (post carrier vs. raw 5-table row) and its own visibility rules.
 */
@Component
public class CommentReads {

	private final CommentIndex commentIndex;

	private final PostSource postSource;

	public CommentReads(CommentIndex commentIndex, PostSource postSource) {
		this.commentIndex = commentIndex;
		this.postSource = postSource;
	}

	/**
	 * All comment post ids attached to the given parent entity, including nested replies
	 * (an empty set for a {@code null} parent, or a parent with no comments).
	 */
	public Set<UUID> commentIds(Kind parentKind, UUID parentId) {
		Set<UUID> ids = commentIndex.expandedIds(parentKind, parentId);
		return ids == null ? Set.of() : ids;
	}

	/**
	 * The comment rows of the given parent (the expanded ids plus one batched fetch),
	 * oldest first — the raw 5-table rows each surface maps to its own wire shape.
	 */
	public List<Product> commentsFor(Kind parentKind, UUID parentId) {
		Set<UUID> ids = commentIds(parentKind, parentId);
		if (ids.isEmpty()) {
			return List.of();
		}
		return postSource.rawByIds(ids)
			.stream()
			.sorted(Comparator.comparing(Product::getCreated, Comparator.nullsLast(Comparator.naturalOrder())))
			.toList();
	}

}

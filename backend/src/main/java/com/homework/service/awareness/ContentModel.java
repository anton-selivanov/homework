package com.homework.service.awareness;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.homework.service.awareness.comments.CommentIndex;
import com.homework.service.awareness.references.ReferenceIndex;
import com.homework.service.awareness.reports.ReportIndex;
import com.homework.util.markdown.CrossLinks.Kind;

/**
 * The single write-path for the three in-memory content caches.
 *
 * <p>
 * The smartlinks graph ({@link ReferenceIndex}), the errand-report read-model
 * ({@link ReportIndex}), and the comment index ({@link CommentIndex}) are all built from
 * the content of posts, occasions and errands by the same handful of content-producing
 * services. Letting each of them reach into all three caches scattered the maintenance
 * across many call sites. Centralising the writes here means a caller declares <em>what
 * changed</em> (a post / errand / occasion was upserted or removed) and never has to know
 * which caches to touch, in what order, or that the update is deferred until the
 * transaction commits.
 *
 * <p>
 * Read access stays with the owning domain: the report service reads {@link ReportIndex}
 * directly (its own read-model), the post service reads {@link CommentIndex} for comment
 * queries, and the link-rendering services read {@link ReferenceIndex} directly. This
 * class is write-only, sits above all three caches, and intentionally knows nothing about
 * their semantics — it only fans a change out to the caches that need it.
 */
@Component
public class ContentModel {

	private final ReferenceIndex crossLinkIndex;

	private final ReportIndex reportIndex;

	private final CommentIndex commentIndex;

	public ContentModel(ReferenceIndex crossLinkIndex, ReportIndex reportIndex, CommentIndex commentIndex) {
		this.crossLinkIndex = crossLinkIndex;
		this.reportIndex = reportIndex;
		this.commentIndex = commentIndex;
	}

	/**
	 * A post was created or updated — refresh all three caches with its current content.
	 */
	public void upsertPost(UUID id, Instant createdAt, String content) {
		crossLinkIndex.upsert(Kind.POST, id, content);
		reportIndex.upsert(id, createdAt, content);
		commentIndex.upsert(id, content);
	}

	/** A post was removed — drop it from all three caches. */
	public void removePost(UUID id) {
		crossLinkIndex.remove(Kind.POST, id);
		reportIndex.remove(id);
		commentIndex.remove(id);
	}

	/** An errand was created or updated — refresh the smartlinks graph. */
	public void upsertErrand(UUID id, String content) {
		crossLinkIndex.upsert(Kind.ERRAND, id, content);
	}

	/** An errand was removed — drop it from the smartlinks graph. */
	public void removeErrand(UUID id) {
		crossLinkIndex.remove(Kind.ERRAND, id);
	}

	/** An occasion was created or updated — refresh the smartlinks graph. */
	public void upsertOccasion(UUID id, String content) {
		crossLinkIndex.upsert(Kind.OCCASION, id, content);
	}

	/** An occasion was removed — drop it from the smartlinks graph. */
	public void removeOccasion(UUID id) {
		crossLinkIndex.remove(Kind.OCCASION, id);
	}

}

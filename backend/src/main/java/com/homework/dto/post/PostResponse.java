package com.homework.dto.post;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Response DTO for study posts.
 *
 * <p>
 * Nullability: {@code subjectId}/{@code subjectName} are null when the post has no
 * subject; {@code authorName} is null when the author account no longer exists (the
 * {@code authorId} itself is preserved from the post). {@code media} holds the post's
 * media, in upload (insertion) order.
 *
 * <p>
 * Comment fields: {@code isComment} is true when the post's content starts with a
 * {@code [Re](...)} link; {@code commentParentKind} is the lowercase parent type ("post",
 * "errand", "occasion") and {@code commentParentId} is the parent's id — both are null
 * when the post is not a comment.
 */
public record PostResponse(UUID id, String title, String excerpt, String content, UUID subjectId, String subjectName,
		Long authorId, String authorName, Instant createdAt, Instant updatedAt, boolean isErrandReport,
		boolean isComment, String commentParentKind, UUID commentParentId, List<MediaResponse> media) {
}

package com.homework.carrier;

import java.time.Instant;
import java.util.UUID;

/**
 * The carrier POJO for a content base row. Every content item is a base row sharing one
 * id space: a plain post is a base row with no ticket ({@link Post}), and an errand is a
 * ticket over its base row ({@link Errand} is a plain carrier POJO too). The product that
 * owns this base row lists its files in {@code product."references"->media} (the
 * product→media edge, D27).
 *
 * <p>
 * The base row carries the fields every content type has: {@code title}, markdown
 * {@code content}, the {@code authorId}, the {@code subjectId}, and the audit timestamps.
 * Both the author and subject references are plain ids by design (see
 * backend/ARCHITECTURE.md, "ID-Based Relationship Pattern"). Media is ownerless (the
 * reference points product→media); its lifecycle is managed explicitly by
 * {@code PostMediaService} and it is always read through {@code MediaRepository}.
 *
 * <p>
 * <b>Plain-post scoping.</b> An errand's base row is an indistinguishable carrier row, so
 * every post surface that must stay plain-post-scoped excludes errand base rows through
 * their ticket (the ticket's {@code references.base} link — see {@code PostService} /
 * {@code PostMediaService} and the bootstrap of the awareness indexes) so an errand row
 * never leaks through the post surface (it is staff-only).
 *
 * <p>
 * <b>Product-primary.</b> The base row is its {@code ["post"]} product row, its id is a
 * fresh UUID, and the write path ({@code ProductWrites}) owns the row — this class is the
 * read/write carrier the services, enrichers and mappers run on, not a JPA entity.
 */
public class ContentBase {

	private UUID id;

	private String title;

	// Shared by all content types; nullable because an errand/occasion base row may
	// carry no markdown, while plain posts always do (enforced by the app).
	private String content;

	// Nullable at the base level: occasions are not authored by a specific account,
	// while plain posts and errands are (enforced by the app).
	private Long authorId;

	private UUID subjectId;

	private Instant createdAt;

	private Instant updatedAt;

	public UUID getId() {
		return id;
	}

	public void setId(UUID id) {
		this.id = id;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getContent() {
		return content;
	}

	public void setContent(String content) {
		this.content = content;
	}

	public Long getAuthorId() {
		return authorId;
	}

	public void setAuthorId(Long authorId) {
		this.authorId = authorId;
	}

	public UUID getSubjectId() {
		return subjectId;
	}

	public void setSubjectId(UUID subjectId) {
		this.subjectId = subjectId;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(Instant createdAt) {
		this.createdAt = createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(Instant updatedAt) {
		this.updatedAt = updatedAt;
	}

}

package com.homework.carrier;

/**
 * A quiz — a named, reusable bank of questions scoped to a subject. Quiz errands point at
 * a quiz (via {@code Errand.quizId}) and take it; {@link QuizQuestion}s belong to it.
 *
 * <p>
 * A plain carrier, not an entity: the bank is product-primary, so the row lives as a
 * {@code ["quiz"]} product and its id is the product UUID. The carrier keeps the wire
 * shape (id/title/subjectId) the wire and the enrichment pipelines consume.
 */
public class Quiz {

	private java.util.UUID id;

	private String title;

	private java.util.UUID subjectId;

	public java.util.UUID getId() {
		return id;
	}

	public void setId(java.util.UUID id) {
		this.id = id;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public java.util.UUID getSubjectId() {
		return subjectId;
	}

	public void setSubjectId(java.util.UUID subjectId) {
		this.subjectId = subjectId;
	}

}

package com.homework.carrier;

import java.time.Instant;

/**
 * A staff-only errand / task with kind SIMPLE / QUIZ / HABIT — the wire-shaped
 * <em>carrier</em>: a plain POJO the 5-table layers materialize and write with — the
 * ticket (the {@code assignment} row) carries {@code kind}, the {@code assigneeId}, the
 * QUIZ link ({@code quizId}, with the per-errand {@code quizShuffle} display setting),
 * {@code dueAt} and the recurrence, and the shared base row (the {@link Post} row — id
 * space, media home, content-search home) supplies {@code title}, the markdown
 * {@code content}, the {@code authorId} (the errand's <em>owner</em>, who controls it),
 * the {@code subjectId} and the audit timestamps — so an errand's id IS its base row's
 * id. The {@code assigneeId} does the work; SIMPLE errands carry their own
 * {@link ErrandTask}s and HABIT errands their streak state (the record model).
 */
public class Errand extends Post {

	private ErrandKind kind;

	private Long assigneeId;

	/** The quiz (question bank) this QUIZ errand takes; {@code null} for other kinds. */
	private java.util.UUID quizId;

	/** Whether to shuffle the quiz's questions when it is taken (per errand). */
	private Boolean quizShuffle = false;

	private Instant dueAt;

	private Boolean isRecurring = false;

	private String recurrenceRule;

	public ErrandKind getKind() {
		return kind;
	}

	public void setKind(ErrandKind kind) {
		this.kind = kind;
	}

	public Long getAssigneeId() {
		return assigneeId;
	}

	public void setAssigneeId(Long assigneeId) {
		this.assigneeId = assigneeId;
	}

	public java.util.UUID getQuizId() {
		return quizId;
	}

	public void setQuizId(java.util.UUID quizId) {
		this.quizId = quizId;
	}

	public Boolean getQuizShuffle() {
		return quizShuffle;
	}

	public void setQuizShuffle(Boolean quizShuffle) {
		this.quizShuffle = quizShuffle;
	}

	public Instant getDueAt() {
		return dueAt;
	}

	public void setDueAt(Instant dueAt) {
		this.dueAt = dueAt;
	}

	public Boolean getIsRecurring() {
		return isRecurring;
	}

	public void setIsRecurring(Boolean isRecurring) {
		this.isRecurring = isRecurring;
	}

	public String getRecurrenceRule() {
		return recurrenceRule;
	}

	public void setRecurrenceRule(String recurrenceRule) {
		this.recurrenceRule = recurrenceRule;
	}

}

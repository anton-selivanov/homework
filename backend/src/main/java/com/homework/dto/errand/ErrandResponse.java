package com.homework.dto.errand;

import com.homework.carrier.ErrandKind;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * An errand enriched for display: owner/assignee/subject names, the SIMPLE task
 * checklist, and — when applicable — the HABIT streak state and QUIZ summary (pool,
 * submission count, and the most recent score). Sections that do not apply to the
 * errand's kind are {@code null} (e.g. a SIMPLE errand has {@code habit} and {@code quiz}
 * null).
 */
public record ErrandResponse(UUID id, String title, String description, ErrandKind kind, Long ownerId, String ownerName,
		Long assigneeId, String assigneeName, UUID subjectId, String subjectName, Instant dueAt, Boolean isRecurring,
		String recurrenceRule, Double progress, Instant createdAt, Instant updatedAt, Instant archivedAt,
		UUID reportPostId, List<ErrandTaskResponse> tasks, ErrandHabitResponse habit, ErrandQuizResponse quiz) {
}

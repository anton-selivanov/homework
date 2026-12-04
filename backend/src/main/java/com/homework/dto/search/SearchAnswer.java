package com.homework.dto.search;

import java.util.UUID;

/**
 * A submitted quiz answer (an {@code ["answer"]} product) that matched the search: the
 * question's prompt ({@code name}) and the answer value; {@code questionId} and
 * {@code quizId} are the linked question and its bank (the hit links to /quiz/:quizId).
 */
public record SearchAnswer(UUID id, String name, String value, UUID questionId, UUID quizId) {
}

package com.homework.dto.quiz;

import java.util.UUID;

/** A quiz (question bank) with its subject name and the number of questions it holds. */
public record QuizResponse(UUID id, String title, UUID subjectId, String subjectName, Integer questionCount) {
}

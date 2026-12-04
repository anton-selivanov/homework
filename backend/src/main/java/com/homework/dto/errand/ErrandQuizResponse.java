package com.homework.dto.errand;

/**
 * Summary of a QUIZ errand's quiz and its submission history, including the most recent
 * submission (or null when it has not been attempted yet).
 */
public record ErrandQuizResponse(java.util.UUID quizId, String quizTitle, Integer questionCount, Boolean shuffle,
		Integer submissionCount, ErrandQuizSubmissionResponse lastSubmission) {
}

package com.homework.dto.errand;

import java.time.Instant;

/**
 * One quiz attempt's result. {@code score} is the overall score (0.0–1.0, the mean of the
 * per-question scores); the raw per-question answers are stored server-side for the
 * record but not echoed here.
 */
public record ErrandQuizSubmissionResponse(Long id, Instant submittedAt, Integer totalCount, Double score) {
}

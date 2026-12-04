package com.homework.dto.errand;

import java.time.LocalDate;
import java.util.UUID;

/**
 * The running streak state of a HABIT errand. {@code doneToday} tells the client whether
 * the habit has already been completed on the current local date (so a repeat check-in is
 * a no-op).
 */
public record ErrandHabitResponse(Integer currentStreak, Integer longestStreak, LocalDate lastCompletedAt,
		Boolean doneToday, UUID proofPostId) {
}

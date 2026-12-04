package com.homework.dto.quiz;

import com.homework.carrier.QuizQuestionType;

import java.util.List;
import java.util.UUID;

/**
 * A quiz question in its SANITIZED "taking" form — what a student sees when answering a
 * quiz.
 *
 * <p>
 * This deliberately excludes the answer key: for CHOICE it exposes only the option labels
 * (no scores), for ORDER it exposes the item labels in a SHUFFLED order (the stored order
 * is the answer and is never sent), for MATCH it exposes the two sets — the first half
 * the LEFT items, the second half the RIGHT items — each SHUFFLED (the stored pairing is
 * the answer and is never sent), for SORT it exposes the SHUFFLED cards in
 * {@code options} and the SHUFFLED distinct areas in {@code bins} (the stored card→area
 * pairing is the answer and is never sent), and for TEXT it exposes NO keywords at all
 * (they are the answer). Only {@code id}, the {@code prompt}, the {@code type}, and those
 * texts ({@code bins} is empty for every type except SORT) are present, so the correct
 * answers can never leak to the taking UI.
 */
public record QuestionTakeResponse(UUID id, String prompt, QuizQuestionType type, List<String> options,
		List<String> bins) {
}

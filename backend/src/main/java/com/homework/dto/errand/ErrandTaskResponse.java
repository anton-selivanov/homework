package com.homework.dto.errand;

/**
 * A single item in a SIMPLE errand's checklist, in order. {@code weight} is the task's
 * share of the errand's progress (defaults to 1); {@code proofId} is an optional proof
 * post.
 */
public record ErrandTaskResponse(java.util.UUID id, String text, Boolean done, Integer weight, java.util.UUID proofId) {
}

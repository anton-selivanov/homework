package com.homework.dto.search;

import java.util.UUID;

/**
 * A SIMPLE errand's checklist item that matched the search. {@code errandId} is the
 * owning errand's (legacy) id — the frontend links the hit to /errands/:errandId.
 */
public record SearchTask(UUID id, UUID errandId, String text) {
}

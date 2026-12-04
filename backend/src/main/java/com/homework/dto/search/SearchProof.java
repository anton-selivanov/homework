package com.homework.dto.search;

import java.util.UUID;

/**
 * A habit proof (a {@code ["proof"]} product) that matched the search: the habit's title
 * ({@code name}), the proof's note, and the linked evidence post (the hit links to
 * /posts/:evidencePostId).
 */
public record SearchProof(UUID id, String name, String note, UUID evidencePostId) {
}

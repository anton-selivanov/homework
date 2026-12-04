package com.homework.carrier;

import java.time.Instant;

/**
 * One occasion as a plain content row — the carrier the occasion read source
 * ({@code ProductSource}) and the write path ({@code ProductWrites}) share.
 *
 * <p>
 * The occasion's id space, media and content search all live on the row itself; its
 * window fields ({@code startAt}/{@code endAt}/{@code color}/{@code location}) live in
 * the product's registry-governed {@code specs} ({@code OccasionSpec}) and are carried
 * here so the enrichment and response pipelines run unchanged.
 */
public record OccasionRow(java.util.UUID id, String title, String content, Long authorId, java.util.UUID subjectId,
		Instant createdAt, Instant updatedAt, Instant startAt, Instant endAt, String color, String location) {

}

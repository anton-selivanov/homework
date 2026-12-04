package com.homework.dto.paging;

import java.util.List;

/**
 * A page of a list resource: the items for one page plus the paging metadata the client
 * needs to keep scrolling — the 0-based page, the page size actually applied, the total
 * number of matching items, and whether a next page exists.
 *
 * <p>
 * The app's list pipelines (subject visibility, errand-report scoping, favourites
 * ordering, in-memory search) run in memory at this scale, so a page is a window over the
 * final ordered list (see {@code util.Paging}) rather than a database-level
 * {@code Pageable}.
 */
public record PagedResponse<T>(List<T> items, int page, int size, long total, boolean hasMore) {

	/** An empty page (no matching items). */
	public static <T> PagedResponse<T> empty(int page, int size) {
		return new PagedResponse<>(List.of(), page, size, 0, false);
	}
}

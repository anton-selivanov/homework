package com.homework.dto.paging;

import com.homework.util.Paging;

import java.util.List;

/**
 * One paged section of a grouped (multi-domain) result: the items for one domain's page
 * plus whether a next page exists for that domain. Lets a client advance each section
 * with a single shared page cursor — an exhausted section simply reports
 * {@code hasMore = false} while the others keep going.
 */
public record PagedSection<T>(List<T> items, boolean hasMore) {

	/** Window an already-ordered list into one section's page. */
	public static <T> PagedSection<T> of(List<T> all, int page, int size) {
		PagedResponse<T> paged = Paging.page(all, page, size);
		return new PagedSection<>(paged.items(), paged.hasMore());
	}

	/** An empty section (no items in this domain). */
	public static <T> PagedSection<T> empty() {
		return new PagedSection<>(List.of(), false);
	}
}

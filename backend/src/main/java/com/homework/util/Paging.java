package com.homework.util;

import com.homework.dto.paging.PagedResponse;

import java.util.List;

/**
 * In-memory paging of an already-ordered list.
 *
 * <p>
 * The app's list pipelines (subject visibility, errand-report scoping, favourites
 * ordering, in-memory search) filter in memory at this scale — the same "fetch once,
 * filter in memory" approach the services document — so a page is taken as a window over
 * the final ordered list instead of a database query per page.
 *
 * <p>
 * Parameters are defensive: page is clamped to &ge; 0 and size to 1..{@link #MAX_SIZE}
 * (mirroring the controllers' defaults), so a bad client value degrades to a valid page
 * instead of an error.
 */
public final class Paging {

	/** The app-wide default page size (also the frontend's built-in settings default). */
	public static final int DEFAULT_SIZE = 10;

	/** The largest page size a client may request. */
	public static final int MAX_SIZE = 100;

	private Paging() {
	}

	/** Clamp a requested page to a valid (non-negative) page. */
	public static int clampPage(int page) {
		return Math.max(page, 0);
	}

	/** Clamp a requested page size to 1..{@link #MAX_SIZE}. */
	public static int clampSize(int size) {
		return Math.min(Math.max(size, 1), MAX_SIZE);
	}

	/**
	 * Window an already-ordered list into the requested page (the caller owns the
	 * ordering).
	 * @param all the full, ordered result set.
	 * @param page the 0-based page.
	 * @param size the page size (clamped to 1..{@link #MAX_SIZE}).
	 */
	public static <T> PagedResponse<T> page(List<T> all, int page, int size) {
		int p = clampPage(page);
		int s = clampSize(size);
		long total = all.size();
		long from = Math.min((long) p * s, total);
		long to = Math.min(from + s, total);
		return new PagedResponse<>(List.copyOf(all.subList((int) from, (int) to)), p, s, total, to < total);
	}

}

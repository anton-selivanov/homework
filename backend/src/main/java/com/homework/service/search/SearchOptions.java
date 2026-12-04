package com.homework.service.search;

import com.homework.util.Paging;

import java.util.Set;

/**
 * Parameters for a cross-domain search: the query text, which optional post classes to
 * include, which domains to search, and the (per-domain) page. One parameter object keeps
 * the service API from growing another boolean (or overload) — mirroring
 * {@code PostListOptions}.
 */
public record SearchOptions(String query, boolean includeErrandReports, boolean includeComments, Set<String> types,
		int page, int size) {

	/**
	 * The search-page defaults: all domains, no errand reports, no comments, default
	 * page.
	 */
	public static final SearchOptions DEFAULT = new SearchOptions(null, false, false);

	/** Convenience for the query + post-class flags (all domains, default page). */
	public SearchOptions(String query, boolean includeErrandReports, boolean includeComments) {
		this(query, includeErrandReports, includeComments, null, 0, Paging.DEFAULT_SIZE);
	}

}

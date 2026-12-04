package com.homework.controller;

import com.homework.dto.search.SearchResponse;
import com.homework.service.search.SearchOptions;
import com.homework.service.search.SearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Cross-domain content search.
 *
 * <p>
 * A single read endpoint that searches everything the caller may already see by title +
 * body: posts and occasions for every authenticated user, plus — for staff only —
 * errands, quizzes, questions, tasks, answers, proofs, assignments and records (those
 * sections are empty for READER callers).
 */
@RestController
@RequestMapping("/api/search")
@Tag(name = "Search", description = "Cross-domain text search over everything the caller may already see")
public class SearchController {

	private final SearchService searchService;

	public SearchController(SearchService searchService) {
		this.searchService = searchService;
	}

	/**
	 * Case-insensitive multi-word search over the titles and bodies of the content the
	 * caller may already see: posts and occasions, plus staff-only errands, quizzes,
	 * questions, tasks, answers, proofs, assignments and records. A blank query returns
	 * an empty result. Matches per domain are paged independently (?page= / ?size=).
	 * @param q the search text (matched against title + body); optional.
	 * @param includeErrandReports when true, the errand auto-reports of the caller are
	 * included in the post results (default false — hidden).
	 * @param includeComments when true, comment posts are included in the search results
	 * (default false — hidden).
	 * @param types comma-separated domains to search
	 * ("post,errand,occasion,quiz,question,task,answer,proof,assignment,record"); omitted
	 * = all of them.
	 * @param page the 0-based page (per domain).
	 * @param size the page size (default 10, max 100).
	 * @return the matching items grouped by domain (paged sections).
	 */
	@GetMapping
	@Operation(summary = "Search content (paged)",
			description = "Case-insensitive multi-word search over everything the caller may already "
					+ "see: posts and occasions, plus staff-only errands, quizzes, questions, tasks, "
					+ "answers, proofs, assignments and records (empty sections for non-staff). Each "
					+ "matches per domain are paged independently: ?page= (0-based, default 0) and "
					+ "?size= (default 10, max 100). Optional ?types= restricts the domains.")
	@ApiResponse(responseCode = "200", description = "Matching items grouped by domain (paged sections)")
	public SearchResponse search(@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "false") boolean includeErrandReports,
			@RequestParam(defaultValue = "false") boolean includeComments, @RequestParam(required = false) String types,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
		return searchService
			.search(new SearchOptions(q, includeErrandReports, includeComments, parseTypes(types), page, size));
	}

	/** Split a comma-separated ?types= value into a set (blank = null = all domains). */
	private static Set<String> parseTypes(String types) {
		if (types == null || types.isBlank()) {
			return null;
		}
		return Arrays.stream(types.split(","))
			.map(String::trim)
			.filter(type -> !type.isEmpty())
			.collect(Collectors.toSet());
	}

}

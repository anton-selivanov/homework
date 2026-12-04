package com.homework.controller;

import com.homework.dto.account.FavouriteItemResponse;
import com.homework.dto.paging.PagedResponse;
import com.homework.service.account.FavouriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * The viewer's personal favourites: their starred posts, occasions and errands in starred
 * order, paged. Any authenticated user may read their own favourites; the errand portion
 * is empty for non-staff (errands are staff-only content).
 */
@RestController
@RequestMapping("/api/favourites")
@Tag(name = "Favourites", description = "The viewer's starred posts, occasions and errands, in starred order")
public class FavouriteController {

	private final FavouriteService favouriteService;

	public FavouriteController(FavouriteService favouriteService) {
		this.favouriteService = favouriteService;
	}

	@GetMapping
	@Operation(summary = "List favourites",
			description = "Returns the viewer's starred posts, occasions and errands in the order they were "
					+ "starred, paged: ?page= (0-based, default 0) and ?size= (default 10, max 100). "
					+ "Starred ids whose item was deleted or is not visible to this viewer are dropped; "
					+ "errands are included only for staff.")
	@ApiResponse(responseCode = "200", description = "Favourites returned (paged)")
	public PagedResponse<FavouriteItemResponse> list(@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size) {
		return favouriteService.list(page, size);
	}

}

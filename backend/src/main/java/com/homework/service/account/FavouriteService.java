package com.homework.service.account;

import com.homework.dto.account.FavouriteItemResponse;
import com.homework.dto.account.UserSettings;
import com.homework.dto.paging.PagedResponse;
import com.homework.security.CurrentUser;
import com.homework.service.errand.ErrandService;
import com.homework.service.occasion.OccasionService;
import com.homework.service.post.PostService;
import com.homework.util.Paging;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.Map;

/**
 * The viewer's personal favourites: their starred ids (settings) resolved to the matching
 * posts, occasions and errands they can still see, in the order starred, and paged.
 *
 * <p>
 * The starred set is a single id list — the domains own their ids, so each id is resolved
 * against all three domains, through each domain's own batched read path
 * ({@code PostService.listByIds} / {@code OccasionService.listByIds} /
 * {@code ErrandService.listByIds}). That keeps the favourites surface on exactly the
 * pipeline of the domain pages (plain-post scoping, parent/kid visibility, media
 * self-heal, enrichment); items whose entity was deleted or is not visible to this viewer
 * are dropped (silently, unlike the by-id endpoints' 403); errands resolve only for staff
 * — a READER gets an empty errand set, not an error.
 */
@Service
public class FavouriteService {

	private final UserSettingsReader settingsReader;

	private final PostService postService;

	private final OccasionService occasionService;

	private final ErrandService errandService;

	public FavouriteService(UserSettingsReader settingsReader, PostService postService, OccasionService occasionService,
			ErrandService errandService) {
		this.settingsReader = settingsReader;
		this.postService = postService;
		this.occasionService = occasionService;
		this.errandService = errandService;
	}

	/**
	 * Lists the viewer's starred items (posts, occasions, and errands) in the order they
	 * were starred, windowed into the requested page.
	 */
	@Transactional(readOnly = true)
	public PagedResponse<FavouriteItemResponse> list(int page, int size) {
		List<UUID> ids = starredIds();
		if (ids.isEmpty()) {
			return PagedResponse.empty(Paging.clampPage(page), Paging.clampSize(size));
		}
		List<UUID> idList = new ArrayList<>(new LinkedHashSet<>(ids));
		Map<UUID, List<FavouriteItemResponse>> byId = new HashMap<>();

		// Resolve through each domain's own batched read path (one call per domain), so
		// each starred item carries exactly what its domain page would show.
		postService.listByIds(idList)
			.forEach(response -> byId.computeIfAbsent(response.id(), key -> new ArrayList<>())
				.add(FavouriteItemResponse.ofPost(response)));
		occasionService.listByIds(idList)
			.forEach(response -> byId.computeIfAbsent(response.id(), key -> new ArrayList<>())
				.add(FavouriteItemResponse.ofOccasion(response)));
		// Errands: staff-only content — a READER gets none (not an error).
		if (CurrentUser.isStaff()) {
			errandService.listByIds(idList)
				.forEach(response -> byId.computeIfAbsent(response.id(), key -> new ArrayList<>())
					.add(FavouriteItemResponse.ofErrand(response)));
		}

		// Flatten in starred order (ids that matched nothing — deleted or invisible
		// items — are simply skipped).
		List<FavouriteItemResponse> ordered = new ArrayList<>();
		for (UUID id : ids) {
			List<FavouriteItemResponse> hit = byId.get(id);
			if (hit != null) {
				ordered.addAll(hit);
			}
		}
		return Paging.page(ordered, page, size);
	}

	/**
	 * The viewer's starred ids, in starred order — the consolidated {@code favouriteIds}
	 * list in the settings blob (the single source of truth), read through the shared
	 * {@link UserSettingsReader}.
	 */
	private List<UUID> starredIds() {
		UserSettings settings = settingsReader.read(CurrentUser.current());
		if (settings == null || settings.favouriteIds() == null) {
			return List.of();
		}
		return List.copyOf(settings.favouriteIds());
	}

}

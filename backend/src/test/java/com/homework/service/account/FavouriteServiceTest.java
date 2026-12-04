package com.homework.service.account;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.account.FavouriteItemResponse;
import com.homework.dto.paging.PagedResponse;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.post.PostResponse;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.service.errand.ErrandService;
import com.homework.service.occasion.OccasionService;
import com.homework.service.post.PostService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The viewer's starred favourites: consolidated ids resolve against all three domains in
 * starred order, non-staff get no errands, and the result is paged for infinite scroll.
 */
class FavouriteServiceTest {

	private PostService postService;

	private OccasionService occasionService;

	private ErrandService errandService;

	private FavouriteService service;

	private static final UUID SUBJECT = UUID.randomUUID();

	private final UUID postId = UUID.randomUUID();

	private final UUID occasionId = UUID.randomUUID();

	private final UUID errandId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		postService = mock(PostService.class);
		occasionService = mock(OccasionService.class);
		errandService = mock(ErrandService.class);
		service = new FavouriteService(new UserSettingsReader(new ObjectMapper()), postService, occasionService,
				errandService);
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void staffSeeAllThreeKindsInStarredOrderAndPaged() {
		authenticateAs(Role.EDITOR,
				"{\"favouriteIds\":[\"" + postId + "\",\"" + occasionId + "\",\"" + errandId + "\"]}");
		// id 1 = post, 2 = occasion, 3 = errand, starred in that order.
		stubAllThreeKinds();

		PagedResponse<FavouriteItemResponse> page = service.list(0, 10);

		assertEquals(3, page.total());
		assertFalse(page.hasMore());
		assertEquals(List.of("post", "occasion", "errand"),
				page.items().stream().map(FavouriteItemResponse::kind).toList());
		assertEquals(List.of(postId, occasionId, errandId),
				page.items().stream().map(FavouriteItemResponse::id).toList());

		// The infinite-scroll contract: the second single-item page, with hasMore set.
		PagedResponse<FavouriteItemResponse> next = service.list(1, 1);
		assertEquals(List.of("occasion"), next.items().stream().map(FavouriteItemResponse::kind).toList());
		assertTrue(next.hasMore());
	}

	@Test
	void readerGetsNoErrandsButKeepsPostsAndOccasions() {
		authenticateAs(Role.READER,
				"{\"favouriteIds\":[\"" + postId + "\",\"" + occasionId + "\",\"" + errandId + "\"]}");
		stubAllThreeKinds();

		PagedResponse<FavouriteItemResponse> page = service.list(0, 10);

		assertEquals(List.of("post", "occasion"), page.items().stream().map(FavouriteItemResponse::kind).toList());
	}

	@Test
	void noStarredIdsYieldAnEmptyPage() {
		authenticateAs(Role.EDITOR, null);

		PagedResponse<FavouriteItemResponse> page = service.list(0, 10);

		assertTrue(page.items().isEmpty());
		assertEquals(0, page.total());
		assertFalse(page.hasMore());
	}

	/**
	 * Domain hits for ids 1 (post), 2 (occasion), 3 (errand) with their responses.
	 */
	private void stubAllThreeKinds() {
		when(postService.listByIds(anyList())).thenReturn(List.of(post(postId)));
		when(occasionService.listByIds(anyList())).thenReturn(List.of(occasion(occasionId)));
		when(errandService.listByIds(anyList())).thenReturn(List.of(errand(errandId)));
	}

	private void authenticateAs(Role role, String settingsJson) {
		User user = new User();
		user.setId(7L);
		user.setRole(role);
		user.setSettings(settingsJson);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private static PostResponse post(UUID id) {
		return new PostResponse(id, "p", null, null, SUBJECT, "s", 7L, "me", null, null, false, false, null, null,
				List.of());
	}

	private static OccasionResponse occasion(UUID id) {
		return new OccasionResponse(id, "o", null, null, null, null, null, SUBJECT);
	}

	private static ErrandResponse errand(UUID id) {
		return new ErrandResponse(id, "e", null, ErrandKind.SIMPLE, 7L, "me", null, null, SUBJECT, "s", null, null,
				null, null, null, null, null, null, List.of(), null, null);
	}

}

package com.homework.dto.account;

import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.post.PostResponse;
import java.util.UUID;

/**
 * One starred item, whatever its domain: the kind, the id, and exactly one of the three
 * payloads (the other two are {@code null}). The favourites endpoint returns these in the
 * order the user starred them, paged.
 */
public record FavouriteItemResponse(String kind, UUID id, PostResponse post, OccasionResponse occasion,
		ErrandResponse errand) {

	public static FavouriteItemResponse ofPost(PostResponse post) {
		return new FavouriteItemResponse("post", post.id(), post, null, null);
	}

	public static FavouriteItemResponse ofOccasion(OccasionResponse occasion) {
		return new FavouriteItemResponse("occasion", occasion.id(), null, occasion, null);
	}

	public static FavouriteItemResponse ofErrand(ErrandResponse errand) {
		return new FavouriteItemResponse("errand", errand.id(), null, null, errand);
	}
}

package com.homework.dto.post;

/**
 * DTO for a single media item attached to a post. Shared by the post response payload and
 * the post-media endpoints.
 */
public record MediaResponse(Long id, String url, String altText) {
}

package com.homework.controller;

import com.homework.dto.post.MediaResponse;
import com.homework.security.RolePolicy;
import com.homework.service.post.PostMediaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import java.util.UUID;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * REST controller for managing media associated with posts. Separated from
 * {@link PostController} to keep a single responsibility per controller. All lookups and
 * mapping are delegated to {@link PostMediaService}.
 */
@RestController
@RequestMapping("/api/post/{postId}/media")
@Tag(name = "Post media", description = "Endpoints for managing media attached to posts")
public class PostMediaController {

	private final PostMediaService postMediaService;

	public PostMediaController(PostMediaService postMediaService) {
		this.postMediaService = postMediaService;
	}

	@PostMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Upload media",
			description = "Uploads a media file (image, video, document, …) associated with a post")
	@ApiResponse(responseCode = "200", description = "Media uploaded successfully")
	@ApiResponse(responseCode = "400", description = "Failed to read or store the file")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "Post not found")
	public MediaResponse uploadPostMedia(@PathVariable UUID postId, @RequestParam("file") MultipartFile file,
			@RequestParam(value = "altText", required = false) String altText) {
		return postMediaService.uploadMedia(postId, file, altText);
	}

	@GetMapping
	@Operation(summary = "List media", description = "Retrieves all media of a post, sorted by display order")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved media")
	@ApiResponse(responseCode = "404", description = "Post not found")
	public List<MediaResponse> getPostMedia(@PathVariable UUID postId) {
		return postMediaService.getMediaForPost(postId);
	}

	/**
	 * Updates the alternative text / label of a media item. Omitting {@code altText} (or
	 * sending it empty) clears the alt text.
	 */
	@PutMapping("/{mediaId}/alt")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Update media alt text",
			description = "Updates the alternative text / label of a media item; omitting altText clears it")
	@ApiResponse(responseCode = "200", description = "Alt text updated successfully")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "Media not found")
	public void updateMediaAltText(@PathVariable UUID postId, @PathVariable Long mediaId,
			@RequestParam(value = "altText", required = false) String altText) {
		postMediaService.updateAltText(postId, mediaId, altText);
	}

	@DeleteMapping("/{mediaId}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete media", description = "Deletes a media item from a post")
	@ApiResponse(responseCode = "204", description = "Media deleted successfully")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "Media not found")
	public void deletePostMedia(@PathVariable UUID postId, @PathVariable Long mediaId) {
		postMediaService.deleteMedia(postId, mediaId);
	}

}

package com.homework.controller;

import com.homework.dto.paging.PagedResponse;
import com.homework.dto.post.PostCreateRequest;
import com.homework.dto.post.PostResponse;
import com.homework.dto.post.PostUpdateRequest;
import com.homework.security.RolePolicy;
import com.homework.service.post.PostListOptions;
import com.homework.service.post.PostService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for managing study posts (CRUD). Image endpoints live in
 * {@link PostMediaController}.
 */
@RestController
@RequestMapping("/api/post")
@Tag(name = "Posts", description = "Endpoints for managing study posts")
public class PostController {

	private final PostService postService;

	public PostController(PostService postService) {
		this.postService = postService;
	}

	@GetMapping
	@Operation(summary = "Get posts (paged)",
			description = "Retrieves all study posts ordered by creation date descending. Optional ?subjectId= filter. "
					+ "Errand auto-reports are hidden unless ?includeErrandReports=true, in which case only the "
					+ "viewer's own (owner/assignee) reports appear. Comments (posts with a [Re](...) parent link) "
					+ "are hidden unless ?includeComments=true. "
					+ "Paged: ?page= (0-based, default 0) and ?size= (default 10, max 100).")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved a page of posts")
	public PagedResponse<PostResponse> getAllPosts(@RequestParam(required = false) UUID subjectId,
			@RequestParam(defaultValue = "false") boolean includeErrandReports,
			@RequestParam(defaultValue = "false") boolean includeComments, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size) {
		PostListOptions options = new PostListOptions(includeErrandReports, includeComments);
		return subjectId != null ? postService.getPostsBySubject(subjectId, options, page, size)
				: postService.getAllPosts(options, page, size);
	}

	@GetMapping(params = "parentKind")
	@Operation(summary = "Get comments for a parent entity",
			description = "Returns the posts that are comments on the given parent entity "
					+ "(identified by ?parentKind=post|errand|occasion and ?parentId=<id>).")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved comments")
	public List<PostResponse> getComments(@RequestParam String parentKind, @RequestParam UUID parentId) {
		return postService.getCommentsForParent(parentKind, parentId);
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get post by ID", description = "Retrieves a single post by its unique ID")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved post")
	@ApiResponse(responseCode = "404", description = "Post not found")
	public PostResponse getPostById(@PathVariable UUID id) {
		return postService.getPostById(id);
	}

	@PostMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Create post", description = "Creates a new study post; the author is the authenticated user")
	@ApiResponse(responseCode = "200", description = "Post created successfully")
	@ApiResponse(responseCode = "400", description = "Invalid input")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	public PostResponse createPost(@Valid @RequestBody PostCreateRequest request) {
		return postService.createPost(request);
	}

	@PutMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Update post", description = "Updates an existing post")
	@ApiResponse(responseCode = "200", description = "Post updated successfully")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "Post not found")
	public PostResponse updatePost(@PathVariable UUID id, @Valid @RequestBody PostUpdateRequest request) {
		return postService.updatePost(id, request);
	}

	@DeleteMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete post", description = "Deletes a post from the system")
	@ApiResponse(responseCode = "204", description = "Post deleted successfully")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "Post not found")
	public void deletePost(@PathVariable UUID id) {
		postService.deletePost(id);
	}

}

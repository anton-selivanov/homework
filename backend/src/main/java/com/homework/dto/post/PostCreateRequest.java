package com.homework.dto.post;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request DTO for creating a new study post.
 */
public record PostCreateRequest(
		@NotBlank(message = "Post title is required") @Size(max = 255,
				message = "Post title must not exceed 255 characters") String title,

		@NotBlank(message = "Post content is required") String content,

		@NotNull(message = "Subject ID is required") UUID subjectId) {
}

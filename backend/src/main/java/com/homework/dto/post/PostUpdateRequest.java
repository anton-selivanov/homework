package com.homework.dto.post;

import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Request DTO for updating an existing study post. Fields are optional to allow partial
 * updates: a non-null field overwrites the current value, a null field is left unchanged.
 * A blank (whitespace) {@code title} or {@code content} is ignored and treated as "no
 * change" — a post's title/content are required and cannot be blanked through an update.
 * A provided {@code subjectId}, when non-null, must reference an existing subject
 * (otherwise the update is rejected with a 404). The author cannot be set by the client;
 * the server re-stamps it to the acting user on every update (author = last editor).
 */
public record PostUpdateRequest(@Size(max = 255, message = "Post title must not exceed 255 characters") String title,

		String content,

		UUID subjectId) {
}

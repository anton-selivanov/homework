package com.homework.dto.subject;

/**
 * Response DTO for subjects.
 *
 * <p>
 * {@code postCount} is the number of posts currently filed under the subject; it lets the
 * posts-page subject filter surface each subject's popularity (and shows empty subjects
 * with a count of 0).
 */
public record SubjectResponse(java.util.UUID id, String name, String description, String color, Integer orderNumber,
		boolean parent, Integer postCount) {
}

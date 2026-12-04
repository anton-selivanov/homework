package com.homework.dto.seed;

import java.util.List;

/**
 * A seeder's captured members, keyed by each section's dedup key — subjects by name,
 * users by login, posts / occasions / errands / quizzes by title. The membership set the
 * detail-page 🌱 toggle reads to know whether an entity is already in the seeder.
 */
public record SeedMembers(List<String> subjects, List<String> users, List<String> posts, List<String> occasions,
		List<String> errands, List<String> quizzes) {

}

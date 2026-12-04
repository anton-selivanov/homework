package com.homework.util.markdown;

/**
 * Utility class for analyzing post content: generating plain-text excerpts by stripping
 * markdown formatting.
 */
public final class PostContentAnalyzer {

	private PostContentAnalyzer() {
	}

	/**
	 * Generates an excerpt from the content by taking the first 200 characters and
	 * stripping markdown formatting.
	 * @param content The raw markdown content
	 * @return A truncated excerpt string
	 */
	public static String generateExcerpt(String content) {
		if (content == null || content.isEmpty()) {
			return "";
		}

		// Strip common markdown characters for a cleaner excerpt
		String cleaned = content.replaceAll("#+", "") // Remove headers
			.replaceAll("\\[(.*?)\\]\\(.*?\\)", "$1") // Replace links with just text
			.replaceAll("!\\[.*?\\]\\(.*?\\)", "") // Remove media links
			.replaceAll("\\*\\*", "") // Remove bold markers
			.replaceAll("\\*", "") // Remove italic markers
			.replaceAll("`", "") // Remove code markers
			.trim();

		if (cleaned.length() <= 200) {
			return cleaned;
		}
		return cleaned.substring(0, 200) + "...";
	}

}

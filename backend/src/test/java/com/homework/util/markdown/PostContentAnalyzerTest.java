package com.homework.util.markdown;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the pure (dependency-free) {@link PostContentAnalyzer} excerpt helper.
 */
class PostContentAnalyzerTest {

	@Test
	void generateExcerpt_stripsMarkdownAndTruncates() {
		assertEquals("", PostContentAnalyzer.generateExcerpt(null));
		assertEquals("", PostContentAnalyzer.generateExcerpt(""));
		assertEquals("Hello world", PostContentAnalyzer.generateExcerpt("Hello **world**"));
		String excerpt = PostContentAnalyzer.generateExcerpt("a".repeat(250));
		assertEquals(203, excerpt.length()); // 200 chars + "..."
		assertTrue(excerpt.endsWith("..."));
	}

}

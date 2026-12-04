package com.homework.util.markdown;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pure-markdown helpers used by the media self-heal rules: image-link extraction,
 * dangling-reference detection and targeted removal.
 */
class MarkdownMediaTest {

	@Test
	void imageUrlsExtractsReferencedUrls() {
		String content = "Intro\n![a](/uploads/images/1.png)\nmid ![b](/uploads/images/2.png)";
		assertEquals(Set.of("/uploads/images/1.png", "/uploads/images/2.png"), MarkdownMedia.imageUrls(content));
	}

	@Test
	void imageUrlsEmptyWhenNoImages() {
		assertTrue(MarkdownMedia.imageUrls("just text, no images").isEmpty());
	}

	@Test
	void imageUrlsNullSafe() {
		assertTrue(MarkdownMedia.imageUrls(null).isEmpty());
	}

	@Test
	void danglingImageRefsReturnsOnlyUnknownUrls() {
		String content = "![a](/uploads/images/1.png) ![b](/uploads/images/2.png)";
		Set<String> known = Set.of("/uploads/images/1.png");
		assertEquals(Set.of("/uploads/images/2.png"), MarkdownMedia.danglingImageRefs(content, known));
	}

	@Test
	void danglingImageRefsIgnoresExternalEmbeds() {
		// A YouTube embed is plain markdown with no backing media row — never pruned.
		String content = "![watch](https://www.youtube.com/watch?v=abc123)";
		assertTrue(MarkdownMedia.danglingImageRefs(content, Set.of()).isEmpty());
	}

	@Test
	void danglingImageRefsPrunesLocalButKeepsExternal() {
		String content = "![x](/uploads/media/missing.png) " + "![short](https://youtu.be/def456)";
		Set<String> known = Set.of("/uploads/media/other.png");
		assertEquals(Set.of("/uploads/media/missing.png"), MarkdownMedia.danglingImageRefs(content, known));
	}

	@Test
	void removeImageRefsDropsOnlyMatchingLinks() {
		String content = "keep ![a](/uploads/images/1.png) drop ![b](/uploads/images/2.png) tail";
		String result = MarkdownMedia.removeImageRefs(content, Set.of("/uploads/images/2.png"));
		assertEquals("keep ![a](/uploads/images/1.png) drop  tail", result);
	}

	@Test
	void removeImageRefsUnchangedWhenNothingToRemove() {
		String content = "![a](/uploads/images/1.png)";
		assertEquals(content, MarkdownMedia.removeImageRefs(content, Set.of()));
		assertEquals(content, MarkdownMedia.removeImageRefs(content, null));
	}

	@Test
	void removeImageRefsNullSafe() {
		assertNull(MarkdownMedia.removeImageRefs(null, Set.of("x")));
	}

}

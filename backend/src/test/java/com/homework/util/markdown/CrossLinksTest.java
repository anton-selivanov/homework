package com.homework.util.markdown;

import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.util.markdown.CrossLinks.Link;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for the pure {@link CrossLinks} SmartLink parser — the same three internal
 * link shapes the frontend's {@code SmartLink.tsx} renders.
 */
class CrossLinksTest {

	private static final UUID POST_45 = UUID.fromString("11111111-1111-1111-1111-111111111111");

	private static final UUID ERRAND_123 = UUID.fromString("22222222-2222-2222-2222-222222222222");

	private static final UUID OCCASION_7 = UUID.fromString("33333333-3333-3333-3333-333333333333");

	private static final UUID POST_1 = UUID.fromString("44444444-4444-4444-4444-444444444444");

	@Test
	void findsPostErrandAndOccasionLinks() {
		String content = "See [notes](/posts/" + POST_45 + "), [this errand](/errands/" + ERRAND_123 + ") and"
				+ " [lab](/schedule/occasion?occasionId=" + OCCASION_7 + ").";

		assertEquals(Set.of(new Link(Kind.POST, POST_45), new Link(Kind.ERRAND, ERRAND_123),
				new Link(Kind.OCCASION, OCCASION_7)), CrossLinks.links(content));
	}

	@Test
	void ignoresExternalAnchorAndMailtoLinks() {
		String content = "[ext](https://example.com), [section](#heading) and [mail](mailto:a@b.c)";

		assertTrue(CrossLinks.links(content).isEmpty());
	}

	@Test
	void dedupesRepeatsAndHandlesBlankOrNull() {
		assertEquals(Set.of(new Link(Kind.POST, POST_1)),
				CrossLinks.links("[a](/posts/" + POST_1 + ") [b](/posts/" + POST_1 + ")"));

		assertTrue(CrossLinks.links("").isEmpty());
		assertTrue(CrossLinks.links(null).isEmpty());
	}

	@Test
	void ignoresUploadsAndUnknownPaths() {
		String content = "![img](/uploads/media/9.png) and [weird](/foo/3)";

		assertTrue(CrossLinks.links(content).isEmpty());
	}

}

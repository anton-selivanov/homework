package com.homework.util.markdown;

import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.util.markdown.ReGrammar.ReTarget;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the {@code [Re](...)} comment-link grammar: detection, target parsing, and
 * link generation for all three parent entity kinds.
 */
class ReGrammarTest {

	private static final UUID POST_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

	private static final UUID ERRAND_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

	private static final UUID OCCASION_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");

	// --- isComment ---

	@Test
	void nullContentIsNotAComment() {
		assertFalse(ReGrammar.isComment(null));
	}

	@Test
	void emptyContentIsNotAComment() {
		assertFalse(ReGrammar.isComment(""));
	}

	@Test
	void plainContentIsNotAComment() {
		assertFalse(ReGrammar.isComment("Some regular post body."));
	}

	@Test
	void reLinkNotAtStartIsNotAComment() {
		assertFalse(ReGrammar.isComment("Intro text [Re](/posts/" + POST_ID + ") more text"));
	}

	@Test
	void reLinkAtStartIsAComment() {
		assertTrue(ReGrammar.isComment("[Re](/posts/" + POST_ID + ")\n\nMy reply."));
	}

	@Test
	void leadingWhitespaceTolerated() {
		assertTrue(ReGrammar.isComment("  [Re](/posts/" + POST_ID + ")\n\nMy reply."));
	}

	@Test
	void reLinkOnErrandIsAComment() {
		assertTrue(ReGrammar.isComment("[Re](/errands/" + ERRAND_ID + ")"));
	}

	@Test
	void reLinkOnOccasionIsAComment() {
		assertTrue(ReGrammar.isComment("[Re](/schedule/occasion?occasionId=" + OCCASION_ID + ")"));
	}

	@Test
	void differentLabelIsNotAComment() {
		assertFalse(ReGrammar.isComment("[Reply](/posts/" + POST_ID + ")"));
	}

	@Test
	void reLinkInMiddleOfContentIsNotAComment() {
		assertFalse(ReGrammar.isComment("Hello\n\n[Re](/posts/" + POST_ID + ")"));
	}

	// --- reTarget ---

	@Test
	void reTargetReturnsNullForNull() {
		assertNull(ReGrammar.reTarget(null));
	}

	@Test
	void reTargetReturnsNullForPlainContent() {
		assertNull(ReGrammar.reTarget("no link here"));
	}

	@Test
	void reTargetExtractsPostTarget() {
		ReTarget target = ReGrammar.reTarget("[Re](/posts/" + POST_ID + ")\n\nBody");
		assertNotNull(target);
		assertEquals(Kind.POST, target.kind());
		assertEquals(POST_ID, target.id());
	}

	@Test
	void reTargetExtractsErrandTarget() {
		ReTarget target = ReGrammar.reTarget("[Re](/errands/" + ERRAND_ID + ")");
		assertNotNull(target);
		assertEquals(Kind.ERRAND, target.kind());
		assertEquals(ERRAND_ID, target.id());
	}

	@Test
	void reTargetExtractsOccasionTarget() {
		ReTarget target = ReGrammar.reTarget("[Re](/schedule/occasion?occasionId=" + OCCASION_ID + ")");
		assertNotNull(target);
		assertEquals(Kind.OCCASION, target.kind());
		assertEquals(OCCASION_ID, target.id());
	}

	@Test
	void kindStringReturnsLowercase() {
		assertEquals("post", new ReTarget(Kind.POST, POST_ID).kindString());
		assertEquals("errand", new ReTarget(Kind.ERRAND, ERRAND_ID).kindString());
		assertEquals("occasion", new ReTarget(Kind.OCCASION, OCCASION_ID).kindString());
	}

	// --- reLinkFor ---

	@Test
	void reLinkForPost() {
		assertEquals("[Re](/posts/" + POST_ID + ")", ReGrammar.reLinkFor(Kind.POST, POST_ID));
	}

	@Test
	void reLinkForErrand() {
		assertEquals("[Re](/errands/" + ERRAND_ID + ")", ReGrammar.reLinkFor(Kind.ERRAND, ERRAND_ID));
	}

	@Test
	void reLinkForOccasion() {
		assertEquals("[Re](/schedule/occasion?occasionId=" + OCCASION_ID + ")",
				ReGrammar.reLinkFor(Kind.OCCASION, OCCASION_ID));
	}

	@Test
	void roundTripIsConsistent() {
		String link = ReGrammar.reLinkFor(Kind.POST, POST_ID);
		ReTarget target = ReGrammar.reTarget(link);
		assertNotNull(target);
		assertEquals(Kind.POST, target.kind());
		assertEquals(POST_ID, target.id());
	}

}

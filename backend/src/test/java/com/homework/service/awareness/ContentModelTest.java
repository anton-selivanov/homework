package com.homework.service.awareness;

import com.homework.service.awareness.comments.CommentIndex;
import com.homework.service.awareness.references.ReferenceIndex;
import com.homework.service.awareness.reports.ReportIndex;
import com.homework.util.markdown.CrossLinks.Kind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * Pins the {@link ContentModel} fan-out topology (the ADR's "which change touches which
 * caches"): a post touches all three caches, while an errand or an occasion touches only
 * the smartlinks graph. The caches themselves are mocked — this test asserts the facade's
 * routing, not the cache semantics (owned by the index tests).
 */
@ExtendWith(MockitoExtension.class)
class ContentModelTest {

	@Mock
	private ReferenceIndex crossLinkIndex;

	@Mock
	private ReportIndex reportIndex;

	@Mock
	private CommentIndex commentIndex;

	private ContentModel contentModel;

	@BeforeEach
	void setUp() {
		contentModel = new ContentModel(crossLinkIndex, reportIndex, commentIndex);
	}

	private static final String CONTENT = "body with a [link](/posts/9)";

	@Test
	void upsertPostRefreshesAllThreeCaches() {
		UUID id = UUID.randomUUID();
		Instant createdAt = Instant.parse("2026-01-02T03:04:05Z");

		contentModel.upsertPost(id, createdAt, CONTENT);

		verify(crossLinkIndex).upsert(Kind.POST, id, CONTENT);
		verify(reportIndex).upsert(id, createdAt, CONTENT);
		verify(commentIndex).upsert(id, CONTENT);
	}

	@Test
	void removePostDropsItFromAllThreeCaches() {
		UUID id = UUID.randomUUID();

		contentModel.removePost(id);

		verify(crossLinkIndex).remove(Kind.POST, id);
		verify(reportIndex).remove(id);
		verify(commentIndex).remove(id);
	}

	@Test
	void upsertErrandOnlyTouchesTheSmartLinksGraph() {
		UUID id = UUID.randomUUID();

		contentModel.upsertErrand(id, CONTENT);

		verify(crossLinkIndex).upsert(Kind.ERRAND, id, CONTENT);
		verifyNoInteractions(reportIndex, commentIndex);
	}

	@Test
	void removeErrandOnlyTouchesTheSmartLinksGraph() {
		UUID id = UUID.randomUUID();

		contentModel.removeErrand(id);

		verify(crossLinkIndex).remove(Kind.ERRAND, id);
		verifyNoInteractions(reportIndex, commentIndex);
	}

	@Test
	void upsertOccasionOnlyTouchesTheSmartLinksGraph() {
		UUID id = UUID.randomUUID();

		contentModel.upsertOccasion(id, CONTENT);

		verify(crossLinkIndex).upsert(Kind.OCCASION, id, CONTENT);
		verifyNoInteractions(reportIndex, commentIndex);
	}

	@Test
	void removeOccasionOnlyTouchesTheSmartLinksGraph() {
		UUID id = UUID.randomUUID();

		contentModel.removeOccasion(id);

		verify(crossLinkIndex).remove(Kind.OCCASION, id);
		verifyNoInteractions(reportIndex, commentIndex);
	}

}

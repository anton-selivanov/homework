package com.homework.seed;

import com.homework.service.assignment.ErrandSource;
import com.homework.service.errand.ErrandService;
import com.homework.service.occasion.OccasionService;
import com.homework.service.post.PostService;
import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductWrites;
import com.homework.service.subject.SubjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The seed drop cascade: removes the {@code specs.seed}-flagged content in FK-safe order
 * (questions → errands → quizzes → posts/occasions → subjects), each domain service
 * owning its row's removal, and is a no-op with nothing flagged.
 */
class SeedDropTest {

	private ProductStore productStore;

	private ProductWrites productWrites;

	private ErrandSource errandSource;

	private PostService postService;

	private OccasionService occasionService;

	private ErrandService errandService;

	private SubjectService subjectService;

	private SeedDrop seedDrop;

	private final UUID occasionPostId = UUID.randomUUID();

	private final UUID errandId = UUID.randomUUID();

	private final UUID questionId = UUID.randomUUID();

	private final UUID quizId = UUID.randomUUID();

	private final UUID plainPostId = UUID.randomUUID();

	private final UUID subjectId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		productStore = mock(ProductStore.class);
		productWrites = mock(ProductWrites.class);
		errandSource = mock(ErrandSource.class);
		postService = mock(PostService.class);
		occasionService = mock(OccasionService.class);
		errandService = mock(ErrandService.class);
		subjectService = mock(SubjectService.class);
		seedDrop = new SeedDrop(productStore, productWrites, errandSource, postService, occasionService, errandService,
				subjectService);
	}

	@Test
	void dropRemovesFlaggedRowsInDependencyOrder() {
		// One flagged post base (an occasion), and one flagged errand whose id IS its
		// base post's id (the base travels with the errand).
		when(productStore.flaggedSeedProductIds(null))
			.thenReturn(Map.of("occasion", List.of(occasionPostId), "post", List.of(errandId)));
		when(errandSource.flaggedSeedErrandIds(null)).thenReturn(List.of(errandId));
		// The occasion post's product carries the ["occasion"] kind — the kind on the
		// product row decides the delete surface.
		when(productStore.isOccasion(occasionPostId)).thenReturn(true);

		long rows = seedDrop.drop();

		assertEquals(3, rows, "2 posts + 1 errand");
		// FK order: the errand (child of quiz + base post) is removed before its
		// occasion base post; questions/quizzes/subjects are empty here.
		InOrder inOrder = inOrder(errandService, occasionService);
		inOrder.verify(errandService).delete(errandId);
		inOrder.verify(occasionService).deleteOccasion(occasionPostId);
		// The errand's base post (the errand id) is removed by the errand delete —
		// no separate post delete must be attempted for it.
		verify(postService, never()).deletePost(any());
		verify(productStore, never()).removeRow(any(UUID.class));
		verify(productWrites, never()).deleteQuizRow(any(UUID.class));
		verify(subjectService, never()).deleteSubject(any());
	}

	@Test
	void dropRemovesQuestionsQuizzesPlainPostsAndSubjectsInFkOrder() {
		when(productStore.flaggedSeedProductIds(null)).thenReturn(Map.of("question", List.of(questionId), "quiz",
				List.of(quizId), "post", List.of(plainPostId), "subject", List.of(subjectId)));
		when(errandSource.flaggedSeedErrandIds(null)).thenReturn(List.of());
		// The plain post's product is not an occasion — the plain-post surface.
		when(productStore.isOccasion(plainPostId)).thenReturn(false);

		long rows = seedDrop.drop();

		assertEquals(4, rows, "question + quiz + post + subject");
		InOrder inOrder = inOrder(productStore, productWrites, postService, subjectService);
		inOrder.verify(productStore).removeRow(questionId);
		inOrder.verify(productWrites).deleteQuizRow(quizId);
		inOrder.verify(postService).deletePost(plainPostId);
		inOrder.verify(subjectService).deleteSubject(subjectId);
		verify(errandService, never()).delete(any());
		verify(occasionService, never()).deleteOccasion(any());
	}

	@Test
	void countMatchesTheRowsDropWouldRemoveWithoutRemovingAnything() {
		// One plain post, one subject, and one errand whose id IS its base post's id.
		when(productStore.flaggedSeedProductIds("pkg"))
			.thenReturn(Map.of("post", List.of(errandId, plainPostId), "subject", List.of(subjectId)));
		when(errandSource.flaggedSeedErrandIds("pkg")).thenReturn(List.of(errandId));

		assertEquals(4, seedDrop.count("pkg"), "2 posts + 1 subject + 1 errand");

		// A count is read-only — no removal may be attempted.
		verify(productStore, never()).removeRow(any(UUID.class));
		verify(productWrites, never()).deleteQuizRow(any(UUID.class));
		verify(errandService, never()).delete(any());
		verify(postService, never()).deletePost(any());
		verify(occasionService, never()).deleteOccasion(any());
		verify(subjectService, never()).deleteSubject(any());
	}

	@Test
	void countIsZeroWhenNothingIsFlagged() {
		when(productStore.flaggedSeedProductIds("pkg")).thenReturn(Map.of());
		when(errandSource.flaggedSeedErrandIds("pkg")).thenReturn(List.of());

		assertEquals(0, seedDrop.count("pkg"));
	}

	@Test
	void dropIsANoOpWhenNothingIsFlagged() {
		when(productStore.flaggedSeedProductIds(null)).thenReturn(Map.of());
		when(errandSource.flaggedSeedErrandIds(null)).thenReturn(List.of());

		long rows = seedDrop.drop();

		assertEquals(0, rows);
		verify(productStore, never()).removeRow(any(UUID.class));
		verify(productWrites, never()).deleteQuizRow(any(UUID.class));
		verify(errandService, never()).delete(any());
		verify(postService, never()).deletePost(any());
		verify(occasionService, never()).deleteOccasion(any());
		verify(subjectService, never()).deleteSubject(any());
	}

}

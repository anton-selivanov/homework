package com.homework.service.search;

import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.post.PostResponse;
import com.homework.dto.search.SearchResponse;
import com.homework.service.errand.ErrandService;
import com.homework.dto.assignment.AssignmentResponse;
import com.homework.dto.quiz.QuestionOption;
import com.homework.dto.quiz.QuestionResponse;
import com.homework.dto.quiz.QuizResponse;
import com.homework.dto.record.RecordResponse;
import com.homework.dto.search.SearchAnswer;
import com.homework.dto.search.SearchProof;
import com.homework.dto.search.SearchTask;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.QuizQuestion;
import com.homework.entity.Product;
import com.homework.productkinds.AnswerSpec;
import com.homework.productkinds.ProofSpec;
import com.homework.service.assignment.AssignmentService;
import com.homework.service.product.ProductReads;
import com.homework.service.product.ProductSource;
import com.homework.service.quiz.QuestionService;
import com.homework.service.quiz.QuizService;
import com.homework.service.record.RecordService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import com.homework.service.occasion.OccasionService;
import com.homework.service.post.PostListOptions;
import com.homework.service.post.PostService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link SearchService}: the cross-domain match rules (a blank query
 * matches nothing; every word must appear in the title or body, case-insensitively), the
 * staff-only errand scoping (a READER never sees errands — the domain is not even
 * queried), the optional {@code types} filter (unwanted domains are not queried at all),
 * and the per-domain paging.
 *
 * <p>
 * The domain read paths are mocked — this test pins the composition and filtering, not
 * the domain visibility rules (owned by the domain service tests). The caller's role
 * comes from the security context the same way production resolves it
 * ({@code CurrentUser.isStaff()}).
 */
@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

	@Mock
	private PostService postService;

	@Mock
	private OccasionService occasionService;

	@Mock
	private ErrandService errandService;

	@Mock
	private QuizService quizService;

	@Mock
	private QuestionService questionService;

	@Mock
	private AssignmentService assignmentService;

	@Mock
	private RecordService recordService;

	@Mock
	private ProductSource productSource;

	@Mock
	private ProductReads productReads;

	private SearchService searchService;

	@BeforeEach
	void setUp() {
		// Construct after Mockito has injected the mocks (the extension injects them
		// after the test instance is created).
		searchService = new SearchService(postService, occasionService, errandService, quizService, questionService,
				assignmentService, recordService, productSource, productReads);
	}

	@AfterEach
	void clearSecurityContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void blankQueryMatchesNothingAndQueriesNoDomain() {
		authenticateAs(Role.EDITOR);

		SearchResponse response = searchService.search(new SearchOptions("   ", false, false));

		assertEquals(SearchResponse.empty(), response);
		verifyNoInteractions(postService, occasionService, errandService, quizService, questionService,
				assignmentService, recordService, productSource, productReads);
	}

	@Test
	void staffSeesMatchingPostsErrandsAndOccasions() {
		authenticateAs(Role.EDITOR);
		stubStaffReadsEmpty();
		when(postService.getAllPosts(PostListOptions.DEFAULT))
			.thenReturn(List.of(post("Math notes", "about algebra"), post("History", "the wars")));
		when(occasionService.getAllOccasions()).thenReturn(List.of(occasion("Exam", "the math exam")));
		when(errandService.list(null, null, null, null)).thenReturn(List.of(errand("Practice", "do the math drills")));

		SearchResponse response = searchService.search(new SearchOptions("math", false, false));

		assertEquals(List.of("Math notes"), response.posts().items().stream().map(PostResponse::title).toList());
		assertEquals(List.of("Exam"), response.occasions().items().stream().map(OccasionResponse::title).toList());
		assertEquals(List.of("Practice"), response.errands().items().stream().map(ErrandResponse::title).toList());
	}

	@Test
	void multiWordQueryRequiresEveryWordInTitleOrBody() {
		authenticateAs(Role.ADMIN);
		stubStaffReadsEmpty();
		when(postService.getAllPosts(PostListOptions.DEFAULT)).thenReturn(List.of(post("Alpha beta", null),
				post("Alpha only", null), post("Body post", "notes on alpha and beta")));

		SearchResponse response = searchService.search(new SearchOptions("alpha beta", false, false));

		// "Alpha only" lacks the word "beta" and is excluded; the body match is kept.
		assertEquals(List.of("Alpha beta", "Body post"),
				response.posts().items().stream().map(PostResponse::title).toList());
	}

	@Test
	void matchingIsCaseInsensitive() {
		authenticateAs(Role.EDITOR);
		stubStaffReadsEmpty();
		when(postService.getAllPosts(PostListOptions.DEFAULT)).thenReturn(List.of(post("Notes", "about algebra")));

		SearchResponse response = searchService.search(new SearchOptions("ALGEBRA", false, false));

		assertEquals(List.of("Notes"), response.posts().items().stream().map(PostResponse::title).toList());
	}

	@Test
	void readerGetsNoErrandsAndTheErrandDomainIsNotQueried() {
		authenticateAs(Role.READER);
		when(postService.getAllPosts(PostListOptions.DEFAULT)).thenReturn(List.of(post("Post", "needle")));
		when(occasionService.getAllOccasions()).thenReturn(List.of(occasion("Occasion", "needle")));

		SearchResponse response = searchService.search(new SearchOptions("needle", false, false));

		assertTrue(response.errands().items().isEmpty());
		assertTrue(response.quizzes().items().isEmpty());
		assertTrue(response.questions().items().isEmpty());
		assertTrue(response.tasks().items().isEmpty());
		assertTrue(response.answers().items().isEmpty());
		assertTrue(response.proofs().items().isEmpty());
		assertTrue(response.assignments().items().isEmpty());
		assertTrue(response.records().items().isEmpty());
		assertEquals(List.of("Post"), response.posts().items().stream().map(PostResponse::title).toList());
		assertEquals(List.of("Occasion"), response.occasions().items().stream().map(OccasionResponse::title).toList());
	}

	@Test
	void typesFilterRestrictsTheSearchedDomains() {
		authenticateAs(Role.ADMIN);
		when(postService.getAllPosts(PostListOptions.DEFAULT)).thenReturn(List.of(post("Post", "needle")));

		SearchResponse response = searchService
			.search(new SearchOptions("needle", false, false, Set.of("post"), 0, 10));

		assertEquals(List.of("Post"), response.posts().items().stream().map(PostResponse::title).toList());
		assertTrue(response.errands().items().isEmpty());
		assertTrue(response.occasions().items().isEmpty());
		verifyNoInteractions(occasionService, errandService, quizService, questionService, assignmentService,
				recordService, productSource, productReads);
	}

	@Test
	void eachDomainIsPagedIndependently() {
		authenticateAs(Role.EDITOR);
		stubStaffReadsEmpty();
		when(postService.getAllPosts(PostListOptions.DEFAULT))
			.thenReturn(List.of(post("K one", "k"), post("K two", "k"), post("K three", "k")));
		when(occasionService.getAllOccasions()).thenReturn(List.of(occasion("K occasion", "k")));
		when(errandService.list(null, null, null, null)).thenReturn(List.of(errand("K errand", "k")));

		SearchResponse response = searchService.search(new SearchOptions("k", false, false, null, 0, 2));

		assertEquals(2, response.posts().items().size());
		assertTrue(response.posts().hasMore());
		assertEquals(1, response.occasions().items().size());
		assertFalse(response.occasions().hasMore());
		assertEquals(1, response.errands().items().size());
	}

	@Test
	void staffSeesQuizQuestionTaskAnswerProofAssignmentAndRecordMatches() {
		authenticateAs(Role.ADMIN);
		when(postService.getAllPosts(PostListOptions.DEFAULT))
			.thenReturn(List.of(post("Notes", "nothing to find here")));
		when(occasionService.getAllOccasions()).thenReturn(List.of(occasion("Exam", "nothing to find here")));
		UUID quizId = UUID.randomUUID();
		QuizResponse quiz = new QuizResponse(quizId, "needle bank", null, "Math", 1);
		when(quizService.listQuizzes()).thenReturn(List.of(quiz));
		UUID questionId = UUID.randomUUID();
		QuestionResponse question = new QuestionResponse(questionId, quizId, "the needle question", null,
				List.of(new QuestionOption("Paris", BigDecimal.ONE)), null, null);
		when(questionService.listQuestions(quizId)).thenReturn(List.of(question));
		ErrandResponse errand = errand("Drills", "practice needle");
		when(errandService.list(null, null, null, null)).thenReturn(List.of(errand));
		ErrandTask task = new ErrandTask();
		task.setId(UUID.randomUUID());
		task.setErrandId(errand.id());
		task.setText("do the needle drills");
		when(productSource.tasksForErrands(List.of(errand.id()))).thenReturn(Map.of(errand.id(), List.of(task)));
		UUID answerId = UUID.randomUUID();
		Product answer = product(answerId, "needle prompt", "answer-specs", "answer-refs");

		when(productSource.answers()).thenReturn(List.of(answer));
		when(productReads.readSpecs(AnswerSpec.class, answer.getSpecs(), AnswerSpec.defaults()))
			.thenReturn(new AnswerSpec("Paris"));
		when(productReads.readTree(answer.getReferences())).thenReturn(links(questionId.toString()));
		when(productSource.questionsByIds(List.of(questionId))).thenReturn(List.of(questionCarrier(quizId)));
		UUID evidenceId = UUID.randomUUID();
		Product proof = product(UUID.randomUUID(), "needle habit", "proof-specs", "proof-refs");

		when(productSource.proofs()).thenReturn(List.of(proof));
		when(productReads.readSpecs(ProofSpec.class, proof.getSpecs(), ProofSpec.defaults()))
			.thenReturn(new ProofSpec("did it"));
		when(productReads.readTree(proof.getReferences())).thenReturn(links(evidenceId.toString()));
		AssignmentResponse assignment = new AssignmentResponse(UUID.randomUUID(), null, List.of("task-do"),
				"needle assignment", null, null, 7L, null, TS, TS);
		when(assignmentService.listAll()).thenReturn(List.of(assignment));
		RecordResponse record = new RecordResponse(UUID.randomUUID(), "needle event", 7L, null, TS);
		when(recordService.listAll()).thenReturn(List.of(record));

		SearchResponse response = searchService.search(new SearchOptions("needle", false, false));

		assertEquals(List.of("needle bank"), response.quizzes().items().stream().map(QuizResponse::title).toList());
		assertEquals(List.of("the needle question"),
				response.questions().items().stream().map(QuestionResponse::prompt).toList());
		assertEquals(List.of("do the needle drills"), response.tasks().items().stream().map(SearchTask::text).toList());
		assertEquals(List.of("Paris"), response.answers().items().stream().map(SearchAnswer::value).toList());
		assertEquals(quizId, response.answers().items().get(0).quizId());
		assertEquals(List.of("needle habit"), response.proofs().items().stream().map(SearchProof::name).toList());
		assertEquals(evidenceId, response.proofs().items().get(0).evidencePostId());
		assertEquals(List.of("needle assignment"),
				response.assignments().items().stream().map(AssignmentResponse::name).toList());
		assertEquals(List.of("needle event"), response.records().items().stream().map(RecordResponse::event).toList());
	}

	private static final Instant TS = Instant.parse("2026-01-01T00:00:00Z");

	private static final ObjectMapper objectMapper = new ObjectMapper();

	/**
	 * The staff-only reads return nothing (the mocks default to null, not empty lists).
	 */
	private void stubStaffReadsEmpty() {
		when(quizService.listQuizzes()).thenReturn(List.of());
		when(assignmentService.listAll()).thenReturn(List.of());
		when(recordService.listAll()).thenReturn(List.of());
		when(productSource.answers()).thenReturn(List.of());
		when(productSource.proofs()).thenReturn(List.of());
	}

	private static JsonNode links(String id) {
		return objectMapper.createObjectNode().set("links", objectMapper.createArrayNode().add(id));
	}

	private static Product product(UUID id, String name, String specs, String references) {
		Product p = new Product();
		p.setId(id);
		p.setName(name);
		p.setSpecs(specs);
		p.setReferences(references);
		return p;
	}

	private static QuizQuestion questionCarrier(UUID quizId) {
		QuizQuestion q = new QuizQuestion();
		q.setId(UUID.randomUUID());
		q.setQuizId(quizId);
		return q;
	}

	// Fixtures
	// ------------------------------------------------------------------

	/**
	 * Sets the authenticated caller (its role is what {@code CurrentUser.isStaff()} reads
	 * from the security context).
	 */
	private static void authenticateAs(Role role) {
		User user = new User();
		user.setId(7L);
		user.setRole(role);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	private static PostResponse post(String title, String content) {
		return new PostResponse(UUID.randomUUID(), title, null, content, null, null, 7L, "author", null, null, false,
				false, null, null, List.of());
	}

	private static OccasionResponse occasion(String title, String description) {
		return new OccasionResponse(UUID.randomUUID(), title, description, null, null, null, null, null);
	}

	private static ErrandResponse errand(String title, String description) {
		return new ErrandResponse(UUID.randomUUID(), title, description, null, 7L, "owner", null, null, null, null,
				null, null, null, null, null, null, null, null, List.of(), null, null);
	}

}

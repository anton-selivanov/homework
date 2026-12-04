package com.homework.service.post;

import com.homework.security.SubjectAccess;
import com.homework.service.account.NameResolver;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.account.UserLookup;
import com.homework.service.account.UserSettingsReader;
import com.homework.service.audit.AuditService;
import com.homework.service.product.ProductSource;
import com.homework.service.awareness.reports.ReportGrammar;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.post.MediaIntegrityService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.subject.SubjectLookup;

import com.homework.dto.post.PostCreateRequest;
import com.homework.dto.post.PostResponse;
import com.homework.dto.post.PostUpdateRequest;
import com.homework.entity.Person;
import com.homework.carrier.Post;
import com.homework.carrier.Subject;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.mapper.PostMapper;
import com.homework.repository.MediaRepository;

import com.homework.repository.PersonRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the post CRUD invariants: the author is always taken from the authenticated
 * security context, and lookups surface 404s for unknown ids.
 */
class PostServiceTest {

	private static final UUID post1 = UUID.randomUUID();

	private static final UUID post5 = UUID.randomUUID();

	private static final UUID post9 = UUID.randomUUID();

	private static final UUID post11 = UUID.randomUUID();

	private static final UUID post12 = UUID.randomUUID();

	private static final UUID subject3 = UUID.randomUUID();

	private static final UUID errand9 = UUID.randomUUID();

	private PersonRepository personRepository;

	private PersonUserMapper personUserMapper = new PersonUserMapper(new ObjectMapper());

	private MediaRepository mediaRepository;

	private PostMapper postMapper;

	private AuditService auditService;

	private PostMediaService postMediaService;

	private MediaIntegrityService mediaIntegrityService;

	private SubjectAccess subjectAccess;

	private ReportService reportService;

	private ProductSource productSource;

	private com.homework.service.product.ProductWrites productWrites;

	private PostService service;

	@BeforeEach
	void setUp() {
		personRepository = mock(PersonRepository.class);
		mediaRepository = mock(MediaRepository.class);
		postMapper = mock(PostMapper.class);
		auditService = mock(AuditService.class);
		postMediaService = mock(PostMediaService.class);
		mediaIntegrityService = mock(MediaIntegrityService.class);
		subjectAccess = mock(SubjectAccess.class);
		reportService = mock(ReportService.class);
		productSource = mock(ProductSource.class);
		productWrites = mock(com.homework.service.product.ProductWrites.class);
		when(subjectAccess.filterVisible(anyList(), any())).thenAnswer(inv -> inv.getArgument(0));
		ContentModel contentIndex = mock(ContentModel.class);
		com.homework.service.product.ProductMedia productMedia = mock(com.homework.service.product.ProductMedia.class);
		when(productMedia.mediaForBatch(anyList())).thenReturn(Map.of());
		PostEnricher enricher = new PostEnricher(mediaRepository, postMapper, new SubjectLookup(productSource),
				new UserLookup(personRepository, personUserMapper,
						new NameResolver(new UserSettingsReader(new ObjectMapper()))),
				subjectAccess, mediaIntegrityService, productMedia);
		PostDeletion deletion = new PostDeletion(postMediaService, reportService, contentIndex);
		com.homework.service.awareness.comments.CommentReads commentReads = mock(
				com.homework.service.awareness.comments.CommentReads.class);
		service = new PostService(postMapper, auditService, mediaIntegrityService, new SubjectLookup(productSource),
				subjectAccess, reportService, enricher, deletion, contentIndex, commentReads, productSource,
				productWrites);
		when(productSource.subjects()).thenReturn(List.of());
		when(personRepository.findAllById(any(List.class))).thenReturn(List.of());
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private Post post(UUID id) {
		Post p = new Post();
		p.setId(id);
		p.setTitle("post-" + id);
		p.setContent("content");
		return p;
	}

	/**
	 * A person row the materializer maps to the test's account shape (the mapper is the
	 * real one).
	 */
	private Person user(long id, String login) {
		Person p = new Person();
		p.setId(id);
		p.setName("{\"login\":\"" + login + "\"}");
		return p;
	}

	private PostResponse response() {
		return new PostResponse(post1, "t", "t", "c", null, null, 7L, "author", null, null, false, false, null, null,
				List.of());
	}

	private void authenticateAs(long userId) {
		User user = new User();
		user.setId(userId);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);
	}

	@Test
	void getPostByIdReturnsMappedPost() {
		Post p = post(post1);
		when(productSource.plainPostById(post1)).thenReturn(p);
		when(postMapper.toResponse(p, null, null, List.of(), false, false, null, null)).thenReturn(response());

		assertEquals(response(), service.getPostById(post1));
		verify(mediaIntegrityService).repairPost(post1);
	}

	@Test
	void getPostByIdThrows404WhenMissing() {
		when(productSource.plainPostById(post9)).thenThrow(new ResourceNotFoundException("Post not found with id: 9"));
		ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class, () -> service.getPostById(post9));
		assertTrue(ex.getMessage().contains("9"));
	}

	@Test
	void getAllPostsResolvesAuthorNames() {
		Post p = post(post1);
		p.setAuthorId(7L);
		when(productSource.plainPosts()).thenReturn(List.of(p));
		when(personRepository.findAllById(List.of(7L))).thenReturn(List.of(user(7L, "carol")));
		when(postMapper.toResponse(p, null, "carol", List.of(), false, false, null, null)).thenReturn(response());

		assertEquals(1, service.getAllPosts(PostListOptions.DEFAULT).size());
		verify(postMapper).toResponse(p, null, "carol", List.of(), false, false, null, null);
	}

	@Test
	void createPostAssignsAuthenticatedUserAsAuthor() {
		authenticateAs(7L);
		Subject subject = new Subject();
		when(productSource.subjectById(subject3)).thenReturn(subject);
		Post created = post(post11);
		when(postMapper.toEntity(any(PostCreateRequest.class))).thenReturn(created);
		when(productWrites.nextPostId()).thenReturn(post11);
		when(postMapper.toResponse(created, null, null, List.of(), false, false, null, null)).thenReturn(response());

		service.createPost(new PostCreateRequest("t", "c", subject3));

		assertEquals(7L, created.getAuthorId());
		// Step 2.5: the new post is also persisted to the product table (validated +
		// upserted).
		verify(productWrites).writePost(created);
		verify(auditService).log(any(User.class), eq("POST_CREATE"),
				eq("Post created: id=" + post11 + " title=\"post-" + post11 + "\""));
	}

	@Test
	void createPostRejectsUnknownSubject() {
		authenticateAs(7L);
		when(productSource.subjectById(subject3))
			.thenThrow(new ResourceNotFoundException("Subject not found with id: 3"));

		assertThrows(ResourceNotFoundException.class,
				() -> service.createPost(new PostCreateRequest("t", "c", subject3)));
		verify(productWrites, never()).writePost(any(Post.class));
		verify(auditService, never()).log(any(), anyString(), anyString());
	}

	@Test
	void updatePostAppliesOnlyProvidedFields() {
		authenticateAs(7L);
		Post existing = post(post5);
		existing.setTitle("old title");
		when(productSource.plainPostById(post5)).thenReturn(existing);
		when(postMapper.toResponse(existing, null, null, List.of(), false, false, null, null)).thenReturn(response());

		service.updatePost(post5, new PostUpdateRequest("new title", null, null));

		assertEquals("new title", existing.getTitle());
		// Step 2.5: the edit re-persists the product row under the same stable id.
		verify(productWrites).writePost(existing);
		verify(auditService).log(any(User.class), eq("POST_UPDATE"),
				eq("Post updated: id=" + post5 + " title=\"new title\""));
	}

	@Test
	void updatePostRestampsAuthorToCurrentUser() {
		authenticateAs(9L);
		Post existing = post(post5);
		existing.setAuthorId(1L);
		when(productSource.plainPostById(post5)).thenReturn(existing);
		when(postMapper.toResponse(existing, null, null, List.of(), false, false, null, null)).thenReturn(response());

		service.updatePost(post5, new PostUpdateRequest("t", null, null));

		assertEquals(9L, existing.getAuthorId());
	}

	@Test
	void updatePostThrows404WhenMissing() {
		authenticateAs(7L);
		when(productSource.plainPostById(post5)).thenThrow(new ResourceNotFoundException("Post not found with id: 5"));
		assertThrows(ResourceNotFoundException.class,
				() -> service.updatePost(post5, new PostUpdateRequest("x", null, null)));
		verify(auditService, never()).log(any(), anyString(), anyString());
	}

	@Test
	void deletePostCleansUpMediaThenDeletes() {
		authenticateAs(7L);
		Post p = new Post();
		p.setId(post5);
		when(productSource.plainPostById(post5)).thenReturn(p);

		service.deletePost(post5);

		verify(postMediaService).deleteAllForPost(post5);
		// 6.1 slice 17: the product row + map entry is the delete — the legacy base
		// row went with the table's drop.
		verify(productWrites).deletePostRow(post5);
		verify(auditService).log(any(User.class), eq("POST_DELETE"), eq("Post deleted: id=" + post5));
	}

	@Test
	void deletePostThrows404WhenMissing() {
		when(productSource.plainPostById(post5)).thenThrow(new ResourceNotFoundException("Post not found with id: 5"));

		assertThrows(ResourceNotFoundException.class, () -> service.deletePost(post5));
		verify(postMediaService, never()).deleteAllForPost(post5);
		verify(productWrites, never()).deletePostRow(post5);
		verify(auditService, never()).log(any(), anyString(), anyString());
	}

	@Test
	void feedHidesErrandReportsByDefaultAndShowsTheViewersWhenOptedIn() {
		authenticateAs(7L);
		Post normal = new Post();
		normal.setId(post11);
		normal.setContent("hello");
		Post report = new Post();
		report.setId(post12);
		report.setContent("<!-- errand-report:5 -->\n## report");
		when(productSource.plainPosts()).thenReturn(List.of(normal, report));
		when(reportService.isReportPost(post12)).thenReturn(true);
		when(personRepository.findAllById(any(List.class))).thenReturn(List.of());
		when(postMapper.toResponse(normal, null, null, List.of(), false, false, null, null)).thenReturn(response());
		when(postMapper.toResponse(report, null, null, List.of(), true, false, null, null)).thenReturn(response());

		assertEquals(1, service.getAllPosts(PostListOptions.DEFAULT).size());
		verify(reportService, never()).reportPostIdsForViewer();

		when(reportService.reportPostIdsForViewer()).thenReturn(java.util.Set.of(post12));
		assertEquals(2, service.getAllPosts(new PostListOptions(true, false)).size());
	}

	@Test
	void updatePostRejectsAutoGeneratedErrandReports() {
		authenticateAs(7L);
		Post existing = post(post5);
		existing.setContent(ReportGrammar.markerFor(errand9) + "\n## body");
		when(productSource.plainPostById(post5)).thenReturn(existing);

		assertThrows(BadRequestException.class, () -> service.updatePost(post5, new PostUpdateRequest("t", "c", null)));
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void createPostForACommentAlsoWritesTheProductRow() {
		authenticateAs(7L);
		Subject subject = new Subject();
		when(productSource.subjectById(subject3)).thenReturn(subject);
		// A comment is a post row (the [Re](...) first line names the parent) — its
		// create travels createPost, so the step-2.5 dual-write must cover it too.
		Post comment = post(post11);
		comment.setContent("[Re](/posts/42)\n\nGreat post!");
		when(postMapper.toEntity(any(PostCreateRequest.class))).thenReturn(comment);
		when(productWrites.nextPostId()).thenReturn(post11);
		when(postMapper.toResponse(comment, null, null, List.of(), false, false, null, null)).thenReturn(response());

		service.createPost(new PostCreateRequest("Re: parent", "[Re](/posts/42)\n\nGreat post!", subject3));

		// Step 6.1, slice 2: the comment's product row is written at write time —
		// the final slice must not drop the legacy post table under live comments.
		verify(productWrites).writePost(comment);
		verify(auditService).log(any(User.class), eq("POST_CREATE"),
				eq("Post created: id=" + post11 + " title=\"post-" + post11 + "\""));
	}

	@Test
	void deletePostForACommentAlsoRemovesTheProductRow() {
		authenticateAs(7L);
		Post comment = post(post5);
		comment.setContent("[Re](/errands/5)\n\nDone!");
		when(productSource.plainPostById(post5)).thenReturn(comment);

		service.deletePost(post5);

		// Step 6.1, slice 2: the deletion is visible immediately on the 5-table
		// model, not only after the next read's mirror sweep.
		verify(productWrites).deletePostRow(post5);
		verify(auditService).log(any(User.class), eq("POST_DELETE"), eq("Post deleted: id=" + post5));
	}

}

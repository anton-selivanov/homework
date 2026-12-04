package com.homework.service.post;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.comments.CommentReads;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.post.MediaIntegrityService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.subject.SubjectLookup;
import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.util.markdown.ReGrammar;

import com.homework.dto.post.PostCreateRequest;
import com.homework.dto.post.PostResponse;
import com.homework.dto.post.PostUpdateRequest;
import com.homework.dto.paging.PagedResponse;
import com.homework.carrier.Post;
import com.homework.carrier.Subject;
import com.homework.carrier.User;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.mapper.PostMapper;
import com.homework.security.CurrentUser;
import com.homework.service.awareness.reports.ReportGrammar;
import com.homework.service.awareness.ContentModel;
import com.homework.util.PartialUpdate;
import com.homework.util.Paging;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.Set;

/**
 * Service class for managing study posts.
 *
 * <p>
 * Owns post CRUD and the visibility rules. Response enrichment (subject name, author
 * name, and the post's media) is delegated to {@link PostEnricher}; media lifecycle
 * (upload/delete) lives in {@link PostMediaService}; the deletion cascade — including
 * removing the post's media files (DB rows and disk) via
 * {@link PostMediaService#deleteAllForPost} so no orphans accumulate — lives in
 * {@link PostDeletion}.
 */
@Service
public class PostService {

	private static final Logger log = LoggerFactory.getLogger(PostService.class);

	private final PostMapper postMapper;

	private final AuditService auditService;

	private final MediaIntegrityService mediaIntegrityService;

	private final SubjectLookup subjectLookup;

	private final SubjectAccess subjectAccess;

	private final ReportService reportService;

	private final PostEnricher enricher;

	private final PostDeletion deletion;

	private final ContentModel contentIndex;

	/**
	 * The shared comment-thread read core (reply-graph expansion + batched fetch +
	 * oldest-first order) — the comment section's read.
	 */
	private final CommentReads commentReads;

	/**
	 * The read source: the read surfaces below fetch their rows from the {@code product}
	 * table.
	 */
	private final ProductSource productSource;

	/**
	 * The write path: every post create/update/delete validates its specs against the
	 * post kind and persists the product row in the caller's transaction.
	 */
	private final ProductWrites productWrites;

	public PostService(PostMapper postMapper, AuditService auditService, MediaIntegrityService mediaIntegrityService,
			SubjectLookup subjectLookup, SubjectAccess subjectAccess, ReportService reportService,
			PostEnricher enricher, PostDeletion deletion, ContentModel contentIndex, CommentReads commentReads,
			ProductSource productSource, ProductWrites productWrites) {
		this.postMapper = postMapper;
		this.auditService = auditService;
		this.mediaIntegrityService = mediaIntegrityService;
		this.subjectLookup = subjectLookup;
		this.subjectAccess = subjectAccess;
		this.reportService = reportService;
		this.enricher = enricher;
		this.deletion = deletion;
		this.contentIndex = contentIndex;
		this.commentReads = commentReads;
		this.productSource = productSource;
		this.productWrites = productWrites;
	}

	// ------------------------------------------------------------------
	// Reads
	// ------------------------------------------------------------------

	/**
	 * Returns all posts visible to the current user, newest first (posts under parent
	 * subjects are hidden from kids). Media self-heal (rules A + B) runs first. Errand
	 * auto-reports and comments are included only per {@link PostListOptions}; when
	 * reports are included, only the viewer's own (owner or assignee of the linked
	 * errand) appear.
	 */
	@Transactional(readOnly = true)
	public List<PostResponse> getAllPosts(PostListOptions options) {
		List<Post> posts = productSource.plainPosts();
		List<Post> visible = filterReportPosts(filterCommentPosts(posts, options.includeComments()),
				options.includeErrandReports());
		return enricher.read(visible);
	}

	/**
	 * Returns all posts for the given subject, applying the errand-report and comment
	 * visibility rules ({@link PostListOptions}).
	 * @throws AccessDeniedException if a kid filters by a parent subject (403).
	 */
	@Transactional(readOnly = true)
	public List<PostResponse> getPostsBySubject(UUID subjectId, PostListOptions options) {
		subjectAccess.assertSubjectVisible(subjectId);
		List<Post> posts = productSource.plainPostsBySubject(subjectId);
		List<Post> visible = filterReportPosts(filterCommentPosts(posts, options.includeComments()),
				options.includeErrandReports());
		return enricher.read(visible);
	}

	/**
	 * The posts list windowed into the requested page (the client's infinite-scroll
	 * contract): the same pipeline as {@link #getAllPosts(PostListOptions)} — which stays
	 * un-paged for cross-domain readers such as search — then paged.
	 */
	@Transactional(readOnly = true)
	public PagedResponse<PostResponse> getAllPosts(PostListOptions options, int page, int size) {
		return Paging.page(getAllPosts(options), page, size);
	}

	/**
	 * The subject's posts windowed into the requested page (see
	 * {@link #getAllPosts(PostListOptions, int, int)}).
	 * @throws AccessDeniedException if a kid filters by a parent subject (403).
	 */
	@Transactional(readOnly = true)
	public PagedResponse<PostResponse> getPostsBySubject(UUID subjectId, PostListOptions options, int page, int size) {
		return Paging.page(getPostsBySubject(subjectId, options), page, size);
	}

	/**
	 * Batched by-id read path for cross-domain consumers (e.g. FavouriteService): the
	 * same pipeline as the list endpoints ({@link PostEnricher#read}), but ids that are
	 * missing or not visible to the viewer are dropped silently instead of 404/403.
	 */
	@Transactional(readOnly = true)
	public List<PostResponse> listByIds(Collection<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		return enricher.read(productSource.plainPostsByIds(ids));
	}

	/**
	 * Returns the comments (posts with a {@code [Re](...)} parent link) attached to the
	 * given parent entity, newest first.
	 * @param parentKind the parent entity's type ("post", "errand", or "occasion")
	 * @param parentId the parent entity's id
	 * @return the comments, each enriched with author/subject names and media.
	 */
	@Transactional(readOnly = true)
	public List<PostResponse> getCommentsForParent(String parentKind, UUID parentId) {
		Kind kind = Kind.valueOf(parentKind.toUpperCase());
		// All comment ids for the parent, including nested replies (the shared core
		// expands the reply graph until stable).
		Set<UUID> allIds = commentReads.commentIds(kind, parentId);

		if (allIds.isEmpty()) {
			return List.of();
		}
		// One batched fetch instead of one query per comment id (no N+1). The pipeline
		// (plain-post scoping, visibility, media self-heal, enrichment) is
		// order-preserving, so sorting before it is safe.
		List<Post> posts = productSource.plainPostsByIds(allIds)
			.stream()
			.sorted(Comparator.comparing(Post::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())))
			.toList();
		return enricher.read(posts);
	}

	/**
	 * Comments are hidden by default (like errand reports). When {@code includeComments}
	 * is false, any post whose content starts with a {@code [Re](...)} link is removed
	 * from the result.
	 */
	private List<Post> filterCommentPosts(List<Post> posts, boolean includeComments) {
		if (posts == null || posts.isEmpty() || includeComments) {
			return posts == null ? List.of() : posts;
		}
		return posts.stream().filter(p -> !ReGrammar.isComment(p.getContent())).toList();
	}

	/**
	 * Errand auto-reports are a separate class of post: hidden by default, and when the
	 * viewer opts in, only their own (owner/assignee) reports are kept. Non-report posts
	 * are always kept.
	 */
	private List<Post> filterReportPosts(List<Post> posts, boolean includeErrandReports) {
		if (posts == null || posts.isEmpty()) {
			return List.of();
		}
		Set<UUID> visibleReportIds = includeErrandReports ? reportService.reportPostIdsForViewer() : Set.of();
		return posts.stream()
			.filter(p -> !reportService.isReportPost(p.getId()) || visibleReportIds.contains(p.getId()))
			.toList();
	}

	/**
	 * Returns a single post.
	 * @throws ResourceNotFoundException if the post does not exist.
	 * @throws AccessDeniedException if a kid reads a post under a parent subject (403).
	 */
	@Transactional(readOnly = true)
	public PostResponse getPostById(UUID id) {
		// plainPostById carries the 404 + plain-post (non-errand/occasion) contract.
		Post post = productSource.plainPostById(id);
		subjectAccess.assertSubjectVisible(post.getSubjectId());
		mediaIntegrityService.repairPost(id);
		return enricher.buildPostResponse(post);
	}

	// ------------------------------------------------------------------
	// Writes
	// ------------------------------------------------------------------

	/**
	 * Creates a new study post. The author is always the currently authenticated user; it
	 * cannot be supplied by the client. The base row's UUID id is a fresh UUID and the
	 * {@code ["post"]} product row is the write.
	 * @throws ResourceNotFoundException if the referenced subject does not exist.
	 */
	@Transactional
	public PostResponse createPost(PostCreateRequest request) {
		User user = CurrentUser.current();
		Subject subject = subjectLookup.require(request.subjectId());
		subjectAccess.assertSubjectVisible(subject.getId());

		Post post = postMapper.toEntity(request);
		post.setSubjectId(subject.getId());
		post.setAuthorId(user.getId());
		post.setId(productWrites.nextPostId());
		// The write moment: the product stamps come from the carrier.
		Instant now = Instant.now();
		post.setCreatedAt(now);
		post.setUpdatedAt(now);
		// Validate the specs against the post kind and persist the product row before the
		// audit log — a 400 rolls both back (the caller's transaction).
		productWrites.writePost(post);
		auditService.log(user, AuditAction.POST_CREATE,
				"Post created: id=" + post.getId() + " title=\"" + post.getTitle() + "\"");
		log.info("Post created: id={} authorId={}", post.getId(), post.getAuthorId());
		contentIndex.upsertPost(post.getId(), post.getCreatedAt(), post.getContent());
		return enricher.buildPostResponse(post);
	}

	/**
	 * Updates an existing post. A {@code null} field is left unchanged; a non-null value
	 * overwrites it (blank values for title/content are ignored — see
	 * {@link com.homework.util.PartialUpdate}). The author is re-stamped to the currently
	 * authenticated user (last editor).
	 * @throws ResourceNotFoundException if the post does not exist, or a provided
	 * {@code subjectId} references no subject.
	 */
	@Transactional
	public PostResponse updatePost(UUID id, PostUpdateRequest request) {
		User user = CurrentUser.current();
		// plainPostById carries the 404 + plain-post (non-errand/occasion) contract.
		Post existing = productSource.plainPostById(id);
		subjectAccess.assertSubjectVisible(existing.getSubjectId());

		// Report posts are auto-generated by the errand system (a SIMPLE task change,
		// QUIZ submission, or HABIT completion). Editing one through the posts API would
		// corrupt the marker/content the errand tooling relies on, so it is rejected.
		if (ReportGrammar.isReportPost(existing.getContent())) {
			throw new BadRequestException("Report posts are auto-generated and cannot be edited");
		}

		PartialUpdate.required(request.title(), existing::setTitle);
		PartialUpdate.required(request.content(), existing::setContent);
		if (request.subjectId() != null) {
			subjectLookup.requireIfPresent(request.subjectId());
			subjectAccess.assertSubjectVisible(request.subjectId());
			existing.setSubjectId(request.subjectId());
		}
		// Author = last editor: every edit re-stamps the author to the acting user.
		existing.setAuthorId(user.getId());

		// Re-validate the specs and re-persist the product row (upsert under the same
		// stable id) — the product row is the write.
		productWrites.writePost(existing);
		auditService.log(user, AuditAction.POST_UPDATE,
				"Post updated: id=" + id + " title=\"" + existing.getTitle() + "\"");
		log.info("Post updated: id={} authorId={}", id, existing.getAuthorId());
		contentIndex.upsertPost(id, existing.getCreatedAt(), existing.getContent());
		return enricher.buildPostResponse(existing);
	}

	/**
	 * Deletes a post, including all its media: the media rows are removed and their files
	 * on disk are deleted, so no orphaned files remain.
	 * @throws ResourceNotFoundException if the post does not exist.
	 */
	@Transactional
	public void deletePost(UUID id) {
		Post existing = productSource.plainPostById(id);
		subjectAccess.assertSubjectVisible(existing.getSubjectId());
		User user = CurrentUser.current();
		deletion.cascade(id);
		// The product row is the delete.
		productWrites.deletePostRow(id);
		auditService.log(user, AuditAction.POST_DELETE, "Post deleted: id=" + id);
		log.info("Post deleted: id={}", id);
	}

}

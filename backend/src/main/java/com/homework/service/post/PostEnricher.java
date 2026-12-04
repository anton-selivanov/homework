package com.homework.service.post;

import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.homework.dto.post.MediaResponse;
import com.homework.dto.post.PostResponse;
import com.homework.entity.Media;
import com.homework.carrier.Post;
import com.homework.mapper.PostMapper;
import com.homework.repository.MediaRepository;
import com.homework.security.SubjectAccess;
import com.homework.service.account.UserLookup;
import com.homework.service.awareness.reports.ReportGrammar;
import com.homework.service.product.ProductMedia;
import com.homework.service.subject.SubjectLookup;
import com.homework.util.Maps;
import com.homework.util.markdown.ReGrammar;

/**
 * Builds the read-side {@link PostResponse} payloads for posts: applying the shared read
 * pipeline (plain-post scoping, the viewer's parent/kid visibility, media self-heal),
 * then resolving each post's subject name and author name (batched, two lookups total —
 * not one per post), attaching its media, and shaping the response via the mapper.
 *
 * <p>
 * Extracted from {@link PostService} so the service can stay focused on CRUD
 * orchestration — mirroring how the errand domain splits its service from its
 * {@code ErrandEnricher}. {@link #read} is the single home of the post read pipeline,
 * used by every batched post-surface read (the PostService lists and the cross-domain
 * readers such as FavouriteService).
 */
@Component
public class PostEnricher {

	private final MediaRepository mediaRepository;

	private final PostMapper postMapper;

	private final SubjectLookup subjectLookup;

	private final UserLookup userLookup;

	private final SubjectAccess subjectAccess;

	private final MediaIntegrityService mediaIntegrityService;

	private final ProductMedia productMedia;

	public PostEnricher(MediaRepository mediaRepository, PostMapper postMapper, SubjectLookup subjectLookup,
			UserLookup userLookup, SubjectAccess subjectAccess, MediaIntegrityService mediaIntegrityService,
			ProductMedia productMedia) {
		this.mediaRepository = mediaRepository;
		this.postMapper = postMapper;
		this.subjectLookup = subjectLookup;
		this.userLookup = userLookup;
		this.subjectAccess = subjectAccess;
		this.mediaIntegrityService = mediaIntegrityService;
		this.productMedia = productMedia;
	}

	/**
	 * The shared post read pipeline: scopes to plain posts (drops Errand/Occasion
	 * subtypes so they never leak into the post surface), applies the viewer's parent/kid
	 * visibility, self-heals media on disk, then enriches. Batch post-surface reads go
	 * through here so the pipeline lives in one place.
	 */
	public List<PostResponse> read(List<Post> baseRows) {
		List<Post> plain = baseRows.stream().filter(post -> post.getClass() == Post.class).toList();
		List<Post> visible = subjectAccess.filterVisible(plain, Post::getSubjectId);
		mediaIntegrityService.repairPosts(visible.stream().map(Post::getId).toList());
		return enrichPosts(visible);
	}

	/** Enriches a single post via the shared batch path. */
	public PostResponse buildPostResponse(Post post) {
		return enrichPosts(List.of(post)).get(0);
	}

	/**
	 * Enriches a batch of posts, resolving subject names, author names, and media with
	 * one query each.
	 */
	public List<PostResponse> enrichPosts(List<Post> posts) {
		if (posts == null || posts.isEmpty()) {
			return List.of();
		}
		Map<UUID, String> subjectNames = subjectLookup
			.namesFor(posts.stream().map(Post::getSubjectId).filter(Objects::nonNull).distinct().toList());
		Map<Long, String> authorNames = userLookup
			.namesFor(posts.stream().map(Post::getAuthorId).filter(Objects::nonNull).distinct().toList());
		Map<UUID, List<MediaResponse>> mediaByPost = fetchMedia(posts.stream().map(Post::getId).toList());
		return posts.stream().map(post -> {
			// The derived flags are computed once per post here (not in the mapper):
			// a report marker, and the comment target (if any).
			ReGrammar.ReTarget reTarget = ReGrammar.reTarget(post.getContent());
			return postMapper.toResponse(post, Maps.getOrNull(subjectNames, post.getSubjectId()),
					Maps.getOrNull(authorNames, post.getAuthorId()), mediaByPost.getOrDefault(post.getId(), List.of()),
					ReportGrammar.isReportPost(post.getContent()), reTarget != null,
					reTarget != null ? reTarget.kindString() : null, reTarget != null ? reTarget.id() : null);
		}).toList();
	}

	private Map<UUID, List<MediaResponse>> fetchMedia(List<UUID> postIds) {
		// Media is ownerless (D27): a post's files are the media ids its product row
		// lists in "references"->media — resolved for the whole batch in one query.
		Map<UUID, List<Long>> mediaByPost = productMedia.mediaForBatch(postIds);
		Set<Long> all = mediaByPost.values().stream().flatMap(List::stream).collect(Collectors.toSet());
		if (all.isEmpty()) {
			return Map.of();
		}
		Map<Long, Media> byId = mediaRepository.findAllById(all)
			.stream()
			.collect(Collectors.toMap(Media::getId, m -> m));
		return mediaByPost.entrySet()
			.stream()
			.collect(Collectors.toMap(Map.Entry::getKey,
					e -> e.getValue()
						.stream()
						.map(byId::get)
						.filter(Objects::nonNull)
						.map(postMapper::toResponse)
						.toList()));
	}

}

package com.homework.service.post;

import com.homework.entity.Media;
import com.homework.carrier.Post;
import com.homework.carrier.User;
import com.homework.repository.MediaRepository;
import com.homework.security.CurrentUser;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.product.ProductMedia;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.storage.FileStorageService;
import com.homework.util.markdown.MarkdownMedia;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Self-healing data-integrity rules for post media.
 *
 * <p>
 * Two rules, applied on read paths so inconsistencies are repaired the moment they are
 * observed:
 * <ul>
 * <li><b>Rule A (content prune)</b> — strip embedded media links from a post whose URL
 * has no surviving {@code media} row.</li>
 * <li><b>Rule B (media prune)</b> — delete {@code media} rows whose file is gone from
 * disk (an orphaned row would otherwise render a broken media item).</li>
 * </ul>
 *
 * <p>
 * <b>Transaction isolation:</b> the repair methods run in a nested {@code REQUIRES_NEW}
 * transaction, so the repairs commit independently of the caller's (read-only)
 * transaction. This lets read paths trigger the self-heal without violating their
 * read-only contract.
 */
@Service
public class MediaIntegrityService {

	private static final Logger log = LoggerFactory.getLogger(MediaIntegrityService.class);

	private final MediaRepository mediaRepository;

	private final FileStorageService fileStorageService;

	private final AuditService auditService;

	private final ContentModel contentIndex;

	private final ProductMedia productMedia;

	private final ProductSource productSource;

	private final ProductWrites productWrites;

	public MediaIntegrityService(MediaRepository mediaRepository, FileStorageService fileStorageService,
			AuditService auditService, ContentModel contentIndex, ProductMedia productMedia,
			ProductSource productSource, ProductWrites productWrites) {
		this.mediaRepository = mediaRepository;
		this.fileStorageService = fileStorageService;
		this.auditService = auditService;
		this.contentIndex = contentIndex;
		this.productMedia = productMedia;
		this.productSource = productSource;
		this.productWrites = productWrites;
	}

	/**
	 * Repairs media/content integrity for a single post (rules A + B). A no-op when the
	 * post has nothing to repair.
	 *
	 * <p>
	 * Invoked from another bean (the read paths), so this method's {@code REQUIRES_NEW}
	 * proxy opens the repair transaction; the delegation to {@link #repairPosts} is a
	 * self-call and intentionally does <i>not</i> open a second one.
	 */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void repairPost(UUID postId) {
		if (postId != null) {
			repairPosts(List.of(postId));
		}
	}

	/** Repairs media/content integrity for a batch of posts (rules A + B). */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void repairPosts(Collection<UUID> postIds) {
		if (postIds == null || postIds.isEmpty()) {
			return;
		}
		User user = CurrentUser.currentOrNull();
		for (UUID postId : postIds.stream().distinct().toList()) {
			repairOne(postId, user);
		}
	}

	private void repairOne(UUID postId, User user) {
		// baseRowById (the base row is a product row). A missing base row is a no-op.
		Post post;
		try {
			post = productSource.baseRowById(postId);
		}
		catch (RuntimeException e) {
			return;
		}
		// The media edge points product→media (D27): the post's files are the media ids
		// listed in its product row's "references"->media.
		List<Media> media = mediaOf(post);
		int filePruned = pruneMissingFiles(post, media, user);
		int contentPruned = pruneOrphanedContentReferences(post, media, user);
		if (filePruned > 0 || contentPruned > 0) {
			log.info("Self-heal post {}: removed {} missing-file media row(s), {} dangling content link(s)", postId,
					filePruned, contentPruned);
		}
	}

	/** The post's media rows, resolved through its product's media list (D27). */
	private List<Media> mediaOf(Post post) {
		return mediaRepository.findAllById(productMedia.mediaFor(post.getId())).stream().toList();
	}

	/** Rule B: delete this post's media rows whose file no longer exists on disk. */
	private int pruneMissingFiles(Post post, List<Media> media, User user) {
		int removed = 0;
		for (Media mediaRow : media) {
			if (!fileStorageService.exists(mediaRow.getUrl())) {
				productMedia.removeMedia(post.getId(), mediaRow.getId());
				mediaRepository.delete(mediaRow);
				removed++;
				auditService.log(user, AuditAction.MEDIA_FILE_PRUNE, "Self-heal: removed media id=" + mediaRow.getId()
						+ " post=" + post.getId() + " (file missing: " + mediaRow.getUrl() + ")");
			}
		}
		return removed;
	}

	/** Rule A: strip embedded media links that reference no surviving media row. */
	private int pruneOrphanedContentReferences(Post post, List<Media> media, User user) {
		String content = post.getContent();
		if (content == null || content.isEmpty()) {
			return 0;
		}
		Set<String> mediaUrls = media.stream().map(Media::getUrl).collect(Collectors.toSet());
		Set<String> dangling = MarkdownMedia.danglingImageRefs(content, mediaUrls);
		if (dangling.isEmpty()) {
			return 0;
		}
		post.setContent(MarkdownMedia.removeImageRefs(content, dangling));
		// The product row is the write.
		productWrites.writePost(post);
		contentIndex.upsertPost(post.getId(), post.getCreatedAt(), post.getContent());
		auditService.log(user, AuditAction.MEDIA_CONTENT_PRUNE,
				"Self-heal: removed " + dangling.size() + " dangling media link(s) from post=" + post.getId());
		return dangling.size();
	}

}

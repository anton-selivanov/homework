package com.homework.service.post;

import com.homework.service.post.MediaIntegrityService;
import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;

import com.homework.dto.post.MediaResponse;
import com.homework.entity.Media;
import com.homework.carrier.Post;
import com.homework.carrier.Role;
import com.homework.carrier.User;
import com.homework.exception.ResourceNotFoundException;
import com.homework.exception.StorageException;
import com.homework.mapper.PostMapper;
import com.homework.repository.MediaRepository;
import com.homework.security.CurrentUser;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.product.ProductMedia;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.storage.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Service dedicated to handling the media lifecycle of posts: upload, list, alt-text
 * update and deletion.
 *
 * <p>
 * Mutations verify that the media belongs to the post referenced by the request path, so
 * a media item can only be changed through its owning post. All endpoints work off the
 * post id and surface a 404 when the post is missing, so controllers stay thin
 * passthroughs.
 *
 * <p>
 * {@link #deleteAllForPost} is the bulk cleanup used when a whole post is deleted,
 * guaranteeing its media files on disk are removed too.
 */
@Service
public class PostMediaService {

	private static final Logger log = LoggerFactory.getLogger(PostMediaService.class);

	private final MediaRepository mediaRepository;

	private final FileStorageService fileStorageService;

	private final PostMapper postMapper;

	private final AuditService auditService;

	private final MediaIntegrityService mediaIntegrityService;

	private final SubjectAccess subjectAccess;

	private final ProductMedia productMedia;

	private final ProductWrites productWrites;

	private final ProductSource productSource;

	private final ErrandSource errandSource;

	public PostMediaService(MediaRepository mediaRepository, FileStorageService fileStorageService,
			PostMapper postMapper, AuditService auditService, MediaIntegrityService mediaIntegrityService,
			SubjectAccess subjectAccess, ProductMedia productMedia, ProductWrites productWrites,
			ProductSource productSource, ErrandSource errandSource) {
		this.mediaRepository = mediaRepository;
		this.fileStorageService = fileStorageService;
		this.postMapper = postMapper;
		this.auditService = auditService;
		this.mediaIntegrityService = mediaIntegrityService;
		this.subjectAccess = subjectAccess;
		this.productMedia = productMedia;
		this.productWrites = productWrites;
		this.productSource = productSource;
		this.errandSource = errandSource;
	}

	/**
	 * Uploads a media file for a post and returns the saved media as a response DTO. The
	 * file content is streamed straight to disk (never fully buffered in heap), so even
	 * multi-GB uploads stay within a constant memory footprint. The file is written to
	 * storage first; if the DB save fails the file is removed again so no orphans
	 * accumulate on disk.
	 * @throws StorageException if the file cannot be read from the request or written to
	 * storage.
	 */
	@Transactional
	public MediaResponse uploadMedia(UUID postId, MultipartFile file, String altText) {
		User user = CurrentUser.current();
		Post post = requirePost(postId);

		String url;
		try {
			url = fileStorageService.store(file.getInputStream(), file.getOriginalFilename());
		}
		catch (IOException e) {
			throw new StorageException("Failed to store file: " + e.getMessage(), e);
		}

		try {
			// The reference points product→media (D27): the media row is ownerless — its
			// owner is the post's product row, which lists it in "references"->media.
			// Ensure that product row exists first so the media never dangles (step 2.6).
			productWrites.ensureRow(post);
			Media media = new Media();
			media.setUrl(url);
			media.setAltText(altText);
			Media saved = mediaRepository.save(media);
			productMedia.addMedia(post.getId(), saved.getId());
			auditService.log(user, AuditAction.POST_MEDIA_UPLOAD,
					"Image uploaded: post=" + post.getId() + " imageId=" + saved.getId());
			return postMapper.toResponse(saved);
		}
		catch (RuntimeException e) {
			fileStorageService.delete(url);
			throw e;
		}
	}

	/** Lists all media of a post, in reference (upload) order. */
	@Transactional(readOnly = true)
	public List<MediaResponse> getMediaForPost(UUID postId) {
		requirePost(postId);
		mediaIntegrityService.repairPost(postId);
		List<Long> mediaIds = productMedia.mediaFor(postId);
		Map<Long, Media> byId = mediaRepository.findAllById(mediaIds)
			.stream()
			.collect(Collectors.toMap(Media::getId, m -> m));
		return mediaIds.stream().map(byId::get).filter(Objects::nonNull).map(postMapper::toResponse).toList();
	}

	/**
	 * Updates the alt text / label of a media item. A {@code null} value clears it.
	 * @throws ResourceNotFoundException if the media does not exist or does not belong to
	 * the post.
	 */
	@Transactional
	public void updateAltText(UUID postId, Long mediaId, String altText) {
		Media media = findMediaOwnedByPost(postId, mediaId);
		media.setAltText(altText);
		mediaRepository.save(media);
		auditService.log(AuditAction.POST_MEDIA_ALT_UPDATE, "Media alt text updated: post=" + postId + " mediaId="
				+ mediaId + (altText == null ? " (cleared)" : ""));
	}

	/**
	 * Deletes a media item (DB row first, then the file on disk).
	 * @throws ResourceNotFoundException if the media does not exist or does not belong to
	 * the post.
	 */
	@Transactional
	public void deleteMedia(UUID postId, Long mediaId) {
		Media media = findMediaOwnedByPost(postId, mediaId);
		productMedia.removeMedia(postId, mediaId);
		if (!productMedia.referencedElsewhere(mediaId, null)) {
			mediaRepository.delete(media);
			if (!fileStorageService.delete(media.getUrl())) {
				log.warn("Failed to delete stored file for media id={}: {}", mediaId, media.getUrl());
			}
		}
		auditService.log(AuditAction.POST_MEDIA_DELETE, "Media deleted: post=" + postId + " mediaId=" + mediaId);
	}

	/**
	 * Deletes every media row of a post, along with its file on disk. Invoked from
	 * {@code PostService#deletePost} so post deletion leaves no orphaned files behind. A
	 * file that cannot be removed is logged, not fatal, so one bad file does not block
	 * the deletion.
	 */
	@Transactional
	public void deleteAllForPost(UUID postId) {
		UUID owner = postId;
		int removed = 0;
		for (Long mediaId : productMedia.mediaFor(postId)) {
			Media media = mediaRepository.findById(mediaId).orElse(null);
			if (media == null || productMedia.referencedElsewhere(mediaId, owner)) {
				continue; // row already gone, or the file still serves another product
			}
			mediaRepository.delete(media);
			if (!fileStorageService.delete(media.getUrl())) {
				log.warn("Failed to delete stored file for post {} media id={}: {}", postId, media.getId(),
						media.getUrl());
			}
			removed++;
		}
		auditService.log(AuditAction.POST_MEDIA_DELETE_ALL, "All media deleted: post=" + postId + " count=" + removed);
	}

	/**
	 * A media row if — and only if — it is listed in the post's product media edge
	 * ({@code "references"->media}): "a media item may only be modified through its
	 * owning post".
	 */
	private Media findMediaOwnedByPost(UUID postId, Long mediaId) {
		if (!productMedia.mediaFor(postId).contains(mediaId)) {
			throw new ResourceNotFoundException("Media not found with id: " + mediaId);
		}
		return mediaRepository.findById(mediaId)
			.orElseThrow(() -> new ResourceNotFoundException("Media not found with id: " + mediaId));
	}

	private Post requirePost(UUID postId) {
		// baseRowById carries the 404 contract (the base row is a product row).
		Post post = productSource.baseRowById(postId);
		// Errand media is staff-only — the errand is a ticket, so the base row carries a
		// ticket to detect it.
		if (errandSource.isErrandBase(post.getId()) && CurrentUser.current().getRole() == Role.READER) {
			throw new AccessDeniedException("Errand media is staff-only");
		}
		subjectAccess.assertSubjectVisible(post.getSubjectId());
		return post;
	}

}

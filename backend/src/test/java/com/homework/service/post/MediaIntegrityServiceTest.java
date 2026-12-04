package com.homework.service.post;

import com.homework.entity.Media;
import com.homework.carrier.Post;
import com.homework.repository.MediaRepository;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.storage.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the self-heal rules: media rows for missing files are pruned (Rule B) and
 * dangling image links are stripped from post content (Rule A) with an audit trail, while
 * consistent posts are left untouched.
 */
class MediaIntegrityServiceTest {

	private final UUID postId = UUID.randomUUID();

	private final UUID otherPost = UUID.randomUUID();

	private MediaRepository mediaRepository;

	private FileStorageService fileStorageService;

	private AuditService auditService;

	private com.homework.service.product.ProductMedia productMedia;

	private ProductSource productSource;

	private ProductWrites productWrites;

	private ContentModel contentIndex;

	private MediaIntegrityService service;

	@BeforeEach
	void setUp() {
		SecurityContextHolder.clearContext();
		mediaRepository = mock(MediaRepository.class);
		fileStorageService = mock(FileStorageService.class);
		auditService = mock(AuditService.class);
		productMedia = mock(com.homework.service.product.ProductMedia.class);
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		contentIndex = mock(ContentModel.class);
		service = new MediaIntegrityService(mediaRepository, fileStorageService, auditService, contentIndex,
				productMedia, productSource, productWrites);
	}

	private Media media(long id, String url) {
		Media m = new Media();
		m.setId(id);
		m.setUrl(url);
		return m;
	}

	@Test
	void prunesMediaRowWhoseFileIsMissing() {
		Post post = new Post();
		post.setId(postId);
		post.setContent("no images here");
		when(productSource.baseRowById(postId)).thenReturn(post);
		Media good = media(10L, "/uploads/images/good.png");
		Media missing = media(11L, "/uploads/images/missing.png");
		when(productMedia.mediaFor(postId)).thenReturn(List.of(10L, 11L));
		when(mediaRepository.findAllById(List.of(10L, 11L))).thenReturn(List.of(good, missing));
		when(fileStorageService.exists("/uploads/images/good.png")).thenReturn(true);
		when(fileStorageService.exists("/uploads/images/missing.png")).thenReturn(false);

		service.repairPost(postId);

		verify(productMedia).removeMedia(postId, 11L);
		verify(mediaRepository).delete(missing);
		verify(mediaRepository, never()).delete(good);
		verify(auditService).log(any(), eq(AuditAction.MEDIA_FILE_PRUNE), anyString());
	}

	@Test
	void prunesDanglingContentLink() {
		Post post = new Post();
		post.setId(postId);
		post.setContent("before ![ok](/uploads/images/good.png) and ![dead](/uploads/images/gone.png) after");
		when(productSource.baseRowById(postId)).thenReturn(post);
		Media good = media(10L, "/uploads/images/good.png");
		when(productMedia.mediaFor(postId)).thenReturn(List.of(10L));
		when(mediaRepository.findAllById(List.of(10L))).thenReturn(List.of(good));
		when(fileStorageService.exists("/uploads/images/good.png")).thenReturn(true);

		service.repairPost(postId);

		assertEquals("before ![ok](/uploads/images/good.png) and  after", post.getContent());
		// 6.1 slice 17: the content prune re-persists the product row (it is the write).
		verify(productWrites).writePost(post);
		verify(auditService).log(any(), eq(AuditAction.MEDIA_CONTENT_PRUNE), anyString());
	}

	@Test
	void isNoOpWhenConsistent() {
		Post post = new Post();
		post.setId(postId);
		post.setContent("![ok](/uploads/images/good.png)");
		when(productSource.baseRowById(postId)).thenReturn(post);
		Media good = media(10L, "/uploads/images/good.png");
		when(productMedia.mediaFor(postId)).thenReturn(List.of(10L));
		when(mediaRepository.findAllById(List.of(10L))).thenReturn(List.of(good));
		when(fileStorageService.exists("/uploads/images/good.png")).thenReturn(true);

		service.repairPost(postId);

		verify(mediaRepository, never()).delete(any(Media.class));
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void skipsNullPostId() {
		service.repairPost(null);
		verify(productSource, never()).baseRowById(any(UUID.class));
	}

	@Test
	void ignoresMissingPost() {
		// A missing base row is a no-op (the repair swallows the read failure).
		when(productSource.baseRowById(otherPost)).thenThrow(new RuntimeException("Post not found with id: 99"));
		service.repairPost(otherPost);
		verify(productMedia, never()).mediaFor(any(UUID.class));
	}

	@Test
	void repairPostsHandlesEmptyBatch() {
		service.repairPosts(List.of());
		verify(productSource, never()).baseRowById(any(UUID.class));
	}

}

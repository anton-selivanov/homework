package com.homework.service.post;

import com.homework.security.SubjectAccess;
import com.homework.service.audit.AuditService;

import com.homework.dto.post.MediaResponse;
import com.homework.entity.Media;
import com.homework.carrier.Post;
import com.homework.carrier.User;
import com.homework.exception.ResourceNotFoundException;
import com.homework.mapper.PostMapper;
import com.homework.repository.MediaRepository;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.product.ProductMedia;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.storage.FileStorageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the media lifecycle rules on the product→media edge (D27): post ownership
 * through the product's {@code "references"->media}, reference-order display, the M2M
 * shared-file guard (a file still used by another product survives a delete), and the "an
 * image may only be modified through its owning post" invariant.
 */
class PostMediaServiceTest {

	private static final UUID POST_ID = UUID.randomUUID();

	private final UUID otherPost = UUID.randomUUID();

	private MediaRepository mediaRepository;

	private FileStorageService fileStorageService;

	private PostMapper postMapper;

	private AuditService auditService;

	private MediaIntegrityService mediaIntegrityService;

	private SubjectAccess subjectAccess;

	private ProductMedia productMedia;

	private ProductWrites productWrites;

	private ProductSource productSource;

	private PostMediaService service;

	private Post post;

	@BeforeEach
	void setUp() {
		mediaRepository = mock(MediaRepository.class);
		fileStorageService = mock(FileStorageService.class);
		postMapper = mock(PostMapper.class);
		auditService = mock(AuditService.class);
		mediaIntegrityService = mock(MediaIntegrityService.class);
		subjectAccess = mock(SubjectAccess.class);
		productMedia = mock(ProductMedia.class);
		productWrites = mock(ProductWrites.class);
		productSource = mock(ProductSource.class);
		ErrandSource errandSource = mock(ErrandSource.class);
		service = new PostMediaService(mediaRepository, fileStorageService, postMapper, auditService,
				mediaIntegrityService, subjectAccess, productMedia, productWrites, productSource, errandSource);
		post = new Post();
		post.setId(POST_ID);
		// 6.1 slice 17: the base row is a product row (the legacy post table went with
		// its drop) — the ownership guard reads it through the shared source.
		when(productSource.baseRowById(POST_ID)).thenReturn(post);

		// the service resolves the acting user from the security context
		User user = new User();
		user.setId(7L);
		UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("user", null, List.of());
		auth.setDetails(user);
		SecurityContextHolder.getContext().setAuthentication(auth);

		// pass-through mapper so tests can assert on the mapped payload
		when(postMapper.toResponse(any(Media.class))).thenAnswer(inv -> {
			Media m = inv.getArgument(0);
			return new MediaResponse(m.getId(), m.getUrl(), m.getAltText());
		});
	}

	@AfterEach
	void tearDown() {
		SecurityContextHolder.clearContext();
	}

	private MultipartFile catImage() {
		return new MockMultipartFile("file", "cat.png", "image/png", "fake".getBytes(StandardCharsets.UTF_8));
	}

	private Media media(long id, String alt) {
		Media m = new Media();
		m.setId(id);
		m.setUrl("/uploads/media/cat.png");
		m.setAltText(alt);
		return m;
	}

	@Test
	void uploadSavesMediaAndAttachesItToThePostsProduct() throws Exception {
		when(fileStorageService.store(any(InputStream.class), eq("cat.png"))).thenReturn("/uploads/media/cat.png");
		when(mediaRepository.save(any(Media.class))).thenAnswer(inv -> {
			Media m = inv.getArgument(0);
			m.setId(5L);
			return m;
		});

		service.uploadMedia(POST_ID, catImage(), "a cat");

		// D27: the product row (the media's owner) must exist before the edge is written.
		verify(productWrites).ensureRow(post);
		verify(productMedia).addMedia(POST_ID, 5L);
		verify(auditService).log(any(), eq(com.homework.service.audit.AuditAction.POST_MEDIA_UPLOAD), anyString());
	}

	@Test
	void uploadUnknownPostIsNotFound() throws Exception {
		when(productSource.baseRowById(otherPost))
			.thenThrow(new ResourceNotFoundException("Post not found with id: 999"));

		assertThrows(ResourceNotFoundException.class, () -> service.uploadMedia(otherPost, catImage(), null));
		verify(fileStorageService, never()).store(any(InputStream.class), any(String.class));
	}

	@Test
	void uploadCleansUpFileWhenSaveFails() throws Exception {
		when(fileStorageService.store(any(InputStream.class), eq("cat.png"))).thenReturn("/uploads/media/cat.png");
		when(mediaRepository.save(any(Media.class))).thenThrow(new RuntimeException("db down"));

		assertThrows(RuntimeException.class, () -> service.uploadMedia(POST_ID, catImage(), null));
		verify(fileStorageService).delete("/uploads/media/cat.png");
	}

	@Test
	void getMediaForPostReturnsReferenceOrder() {
		Media a = media(1L, null);
		Media b = media(2L, null);
		// reference order is the display order — even when it differs from the id order
		when(productMedia.mediaFor(POST_ID)).thenReturn(List.of(2L, 1L));
		when(mediaRepository.findAllById(List.of(2L, 1L))).thenReturn(List.of(a, b));

		List<MediaResponse> result = service.getMediaForPost(POST_ID);
		assertEquals(List.of(new MediaResponse(2L, b.getUrl(), null), new MediaResponse(1L, a.getUrl(), null)), result);
	}

	@Test
	void getMediaForPostRejectsUnknownPost() {
		when(productSource.baseRowById(otherPost))
			.thenThrow(new ResourceNotFoundException("Post not found with id: 999"));
		assertThrows(ResourceNotFoundException.class, () -> service.getMediaForPost(otherPost));
	}

	@Test
	void updateAltTextOnlyOnOwningPost() {
		Media m = media(5L, "old");
		when(productMedia.mediaFor(POST_ID)).thenReturn(List.of(5L));
		when(mediaRepository.findById(5L)).thenReturn(Optional.of(m));

		service.updateAltText(POST_ID, 5L, "new alt");
		assertEquals("new alt", m.getAltText());
		verify(mediaRepository).save(m);
	}

	@Test
	void updateAltTextRejectsForeignPost() {
		when(productMedia.mediaFor(POST_ID)).thenReturn(List.of(1L));

		assertThrows(ResourceNotFoundException.class, () -> service.updateAltText(POST_ID, 5L, "hacked alt"));
		verify(mediaRepository, never()).save(any(Media.class));
	}

	@Test
	void deleteRemovesEdgeRowAndFileWhenUnshared() {
		Media m = media(5L, null);
		when(productMedia.mediaFor(POST_ID)).thenReturn(List.of(5L));
		when(mediaRepository.findById(5L)).thenReturn(Optional.of(m));
		when(productMedia.referencedElsewhere(5L, null)).thenReturn(false);

		service.deleteMedia(POST_ID, 5L);

		verify(productMedia).removeMedia(POST_ID, 5L);
		verify(mediaRepository).delete(m);
		verify(fileStorageService).delete(m.getUrl());
	}

	@Test
	void deleteKeepsRowAndFileWhenSharedByAnotherProduct() {
		Media m = media(5L, null);
		when(productMedia.mediaFor(POST_ID)).thenReturn(List.of(5L));
		when(mediaRepository.findById(5L)).thenReturn(Optional.of(m));
		// M2M: another product still lists this file — only the edge goes
		when(productMedia.referencedElsewhere(5L, null)).thenReturn(true);

		service.deleteMedia(POST_ID, 5L);

		verify(productMedia).removeMedia(POST_ID, 5L);
		verify(mediaRepository, never()).delete(any(Media.class));
		verify(fileStorageService, never()).delete(anyString());
	}

	@Test
	void deleteRejectsForeignPost() {
		when(productMedia.mediaFor(POST_ID)).thenReturn(List.of(1L));

		assertThrows(ResourceNotFoundException.class, () -> service.deleteMedia(POST_ID, 5L));
		verify(mediaRepository, never()).delete(any(Media.class));
		verify(fileStorageService, never()).delete(anyString());
	}

	@Test
	void deleteAllForPostRemovesOnlyUnsharedMedia() {
		Media a = media(1L, null);
		Media b = media(2L, null);
		when(productMedia.mediaFor(POST_ID)).thenReturn(List.of(1L, 2L));
		when(mediaRepository.findById(1L)).thenReturn(Optional.of(a));
		when(mediaRepository.findById(2L)).thenReturn(Optional.of(b));
		// a is unshared → deleted
		when(productMedia.referencedElsewhere(1L, POST_ID)).thenReturn(false);
		// M2M: b is still served to another product — it survives the post's deletion
		when(productMedia.referencedElsewhere(2L, POST_ID)).thenReturn(true);

		service.deleteAllForPost(POST_ID);

		verify(mediaRepository).delete(a);
		verify(fileStorageService).delete(a.getUrl());
		verify(mediaRepository, never()).delete(b);
		verify(fileStorageService, times(1)).delete(anyString());
	}

	@Test
	void deleteAllForPostIsNoOpWithoutMedia() {
		when(productMedia.mediaFor(POST_ID)).thenReturn(List.of());

		service.deleteAllForPost(POST_ID);

		verify(mediaRepository, never()).delete(any(Media.class));
		verify(fileStorageService, never()).delete(anyString());
	}

}

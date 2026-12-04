package com.homework.service.post;

import com.homework.entity.Media;
import com.homework.repository.MediaRepository;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.storage.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Rule C startup cleanup: disk files not referenced by any media row are removed, while
 * referenced files are kept.
 */
class MediaIntegrityStartupTest {

	private MediaRepository mediaRepository;

	private FileStorageService fileStorageService;

	private AuditService auditService;

	private MediaIntegrityStartup runner;

	@BeforeEach
	void setUp() {
		mediaRepository = mock(MediaRepository.class);
		fileStorageService = mock(FileStorageService.class);
		auditService = mock(AuditService.class);
		runner = new MediaIntegrityStartup(mediaRepository, fileStorageService, auditService);
	}

	private Media mediaWithUrl(String url) {
		Media m = new Media();
		m.setUrl(url);
		return m;
	}

	@Test
	void removesUnreferencedFiles() {
		when(mediaRepository.findAll()).thenReturn(List.of(mediaWithUrl("/uploads/images/fileA.png")));
		when(fileStorageService.listStoredFileNames()).thenReturn(List.of("fileA.png", "fileB.png"));
		when(fileStorageService.delete("fileB.png")).thenReturn(true);

		runner.run(null);

		verify(fileStorageService).delete("fileB.png");
		verify(fileStorageService, never()).delete("fileA.png");
		verify(auditService).log(isNull(), eq(AuditAction.MEDIA_ORPHAN_FILE_CLEANUP), anyString());
	}

	@Test
	void keepsReferencedFiles() {
		when(mediaRepository.findAll()).thenReturn(List.of(mediaWithUrl("/uploads/images/fileA.png")));
		when(fileStorageService.listStoredFileNames()).thenReturn(List.of("fileA.png"));

		runner.run(null);

		verify(fileStorageService, never()).delete(anyString());
		verify(auditService, never()).log(any(), anyString(), anyString());
	}

	@Test
	void noFilesMeansNoWork() {
		when(mediaRepository.findAll()).thenReturn(List.of(mediaWithUrl("/uploads/images/only.png")));
		when(fileStorageService.listStoredFileNames()).thenReturn(List.of());

		runner.run(null);

		verify(fileStorageService, never()).delete(anyString());
	}

}

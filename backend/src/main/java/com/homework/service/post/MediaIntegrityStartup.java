package com.homework.service.post;

import com.homework.StartupOrder;
import com.homework.entity.Media;
import com.homework.repository.MediaRepository;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.storage.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Startup cleanup (Rule C): removes media files that exist on disk but are no longer
 * referenced by any {@code media} row — i.e. orphaned files left behind after a crash
 * between "file written" and "row saved", or by a manual DB edit.
 *
 * <p>
 * Runs once at application start. Ordering matters: this is {@code @Order(1000)}, i.e.
 * <i>after</i> the seeders ({@code DataInitializer} is {@code @Order(0)}), so the media
 * rows/files the seed data creates already exist when the "referenced" set is computed —
 * otherwise seeded files could be mistaken for orphans and deleted. Guarded by
 * {@code app.media.cleanup-orphan-files} (default {@code true}).
 */
@Component
@Order(StartupOrder.ORPHAN_CLEANUP)
@ConditionalOnProperty(name = "app.media.cleanup-orphan-files", havingValue = "true", matchIfMissing = true)
public class MediaIntegrityStartup implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(MediaIntegrityStartup.class);

	private final MediaRepository mediaRepository;

	private final FileStorageService fileStorageService;

	private final AuditService auditService;

	public MediaIntegrityStartup(MediaRepository mediaRepository, FileStorageService fileStorageService,
			AuditService auditService) {
		this.mediaRepository = mediaRepository;
		this.fileStorageService = fileStorageService;
		this.auditService = auditService;
	}

	@Override
	public void run(ApplicationArguments args) {
		Set<String> referenced = mediaRepository.findAll()
			.stream()
			.map(Media::getUrl)
			.map(MediaIntegrityStartup::basename)
			.collect(Collectors.toSet());

		List<String> files = fileStorageService.listStoredFileNames();
		int removed = 0;
		for (String name : files) {
			if (!referenced.contains(name) && fileStorageService.delete(name)) {
				removed++;
				log.info("Startup cleanup: removed orphan file {}", name);
			}
		}
		if (removed > 0) {
			auditService.log(null, AuditAction.MEDIA_ORPHAN_FILE_CLEANUP,
					"Startup: removed " + removed + " orphan file(s) not referenced by any media row");
		}
		log.info("Startup media cleanup complete ({} orphan file(s) removed)", removed);
	}

	private static String basename(String url) {
		if (url == null) {
			return "";
		}
		int i = url.lastIndexOf('/');
		return i >= 0 ? url.substring(i + 1) : url;
	}

}

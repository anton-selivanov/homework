package com.homework.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * Exposes the upload directory (see {@code app.storage.upload-dir}) as a static resource
 * handler so uploaded media are served at {@code /uploads/media/**} by default. The
 * legacy {@code /uploads/images/**} location is also served so pre-existing media files
 * keep resolving.
 */
@Configuration
@EnableConfigurationProperties(StorageProperties.class)
public class WebMvcConfig implements WebMvcConfigurer {

	private final String uploadDir;

	private final String legacyDir;

	public WebMvcConfig(StorageProperties storageProperties) {
		this.uploadDir = storageProperties.getUploadDir();
		this.legacyDir = storageProperties.getLegacyDir();
	}

	@Override
	public void addResourceHandlers(ResourceHandlerRegistry registry) {
		addHandler(registry, uploadDir);
		// Also serve the pre-rename `images` sibling so existing media files
		// keep resolving (e.g. uploads/media alongside the legacy uploads/images).
		if (!legacyDir.equals(normalized(uploadDir))) {
			addHandler(registry, legacyDir);
		}
	}

	private static String normalized(String dir) {
		return Paths.get(dir).normalize().toString().replace('\\', '/');
	}

	private static void addHandler(ResourceHandlerRegistry registry, String dir) {
		registry.addResourceHandler("/" + normalized(dir) + "/**")
			.addResourceLocations("file:" + Paths.get(dir).toAbsolutePath() + "/");
	}

}

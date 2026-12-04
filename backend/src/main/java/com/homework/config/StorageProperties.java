package com.homework.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Paths;

/**
 * Binds the {@code app.storage.*} properties.
 *
 * <p>
 * The upload directory is the single source of truth for where uploaded media live. It is
 * consumed by three places that must never drift apart: {@code LocalFileStorageService}
 * (where files are written / deleted / listed), {@code WebMvcConfig} (the static resource
 * handler) and {@code SecurityConfig} (the public media path and the CORS allow-list).
 *
 * <p>
 * The legacy directory (pre-rename {@code uploads/images}) is derived here so every
 * consumer uses the same computation.
 */
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

	/**
	 * Relative directory where uploads are stored (default {@code uploads/media}). Legacy
	 * files under {@code uploads/images} are still served and managed.
	 */
	private String uploadDir = "uploads/media";

	/**
	 * Ant-style public prefix for the media URL space (default {@code /uploads/**}), used
	 * by the security chain's permit-list and the CORS allow-list. Keep it covering the
	 * first path segment of {@code upload-dir}.
	 */
	private String publicPrefix = "/uploads/**";

	public String getUploadDir() {
		return uploadDir;
	}

	public void setUploadDir(String uploadDir) {
		this.uploadDir = uploadDir;
	}

	public String getPublicPrefix() {
		return publicPrefix;
	}

	public void setPublicPrefix(String publicPrefix) {
		this.publicPrefix = publicPrefix;
	}

	/**
	 * The legacy (pre-rename) media directory, derived as the {@code images} sibling of
	 * the configured upload dir. Used by the static resource handler and the file storage
	 * service so both agree on the path.
	 */
	public String getLegacyDir() {
		return Paths.get(uploadDir).resolveSibling("images").toString();
	}

}

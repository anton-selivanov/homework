package com.homework.service.storage;

import com.homework.config.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Local-disk implementation of {@link FileStorageService}. Uploads are stored under the
 * directory configured via {@code app.storage.upload-dir} (default
 * {@code uploads/media}).
 *
 * <p>
 * Files created before the image→media rename live under the legacy
 * {@code uploads/images} directory; {@link #exists}, {@link #delete} and
 * {@link #listStoredFileNames} check both locations so existing media keeps resolving and
 * the self-heal rules never treat it as missing.
 */
@Service
public class LocalFileStorageService implements FileStorageService {

	private static final Logger log = LoggerFactory.getLogger(LocalFileStorageService.class);

	/**
	 * Legacy location from before the image→media rename (existing files). Derived as the
	 * {@code images} sibling of the configured upload dir, so it is always relative to
	 * the same base (never an absolute CWD path).
	 */
	private final String legacyDir;

	/** File extensions allowed for post attachments. */
	private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
			// Images
			"jpg", "jpeg", "png", "webp", "gif", "svg",
			// Video
			"mp4", "webm",
			// Documents
			"pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "tsv", "rtf", "odt", "ods", "odp", "html",
			"htm", "md", "json", "xml", "yaml", "yml",
			// Archives
			"zip", "rar", "7z", "tar", "gz", "bz2", "xz",
			// Audio
			"mp3", "wav", "ogg", "m4a", "flac", "aac",
			// Other
			"log");

	private final String uploadDir;

	public LocalFileStorageService(StorageProperties storageProperties) {
		this.uploadDir = storageProperties.getUploadDir();
		this.legacyDir = storageProperties.getLegacyDir();
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>
	 * The stored file is renamed to a random UUID (keeping a whitelisted lower-case
	 * extension) so client-supplied file names cannot collide, escape the directory, or
	 * carry executable suffixes.
	 */
	@Override
	public String store(InputStream fileContent, String originalFilename) throws IOException {
		Path uploadPath = Paths.get(uploadDir);
		Files.createDirectories(uploadPath);

		String extension = sanitizeExtension(originalFilename);
		String fileName = extension.isEmpty() ? UUID.randomUUID().toString() : UUID.randomUUID() + "." + extension;
		Path target = uploadPath.resolve(fileName);
		try (InputStream in = fileContent) {
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
		}
		catch (IOException e) {
			// Don't leave a partially-written file on disk if the copy fails
			// (e.g. disk full on a very large upload).
			Files.deleteIfExists(target);
			throw e;
		}

		return "/" + uploadPath + "/" + fileName;
	}

	/**
	 * {@inheritDoc}
	 *
	 * <p>
	 * Flat-layout assumption: only the last path segment of {@code fileUrl} is used, so
	 * stored files must always live directly in an upload directory (the current one or
	 * the legacy pre-rename one).
	 */
	@Override
	public boolean delete(String fileUrl) {
		Path file = resolveFile(fileUrl);
		if (file == null) {
			return false;
		}
		try {
			return Files.deleteIfExists(file);
		}
		catch (IOException e) {
			log.warn("Failed to delete stored file '{}': {}", fileUrl, e.getMessage());
			return false;
		}
	}

	@Override
	public boolean exists(String fileUrl) {
		Path file = resolveFile(fileUrl);
		return file != null && Files.exists(file);
	}

	@Override
	public List<String> listStoredFileNames() {
		Set<String> names = new LinkedHashSet<>();
		collectFileNames(uploadDir, names);
		if (!legacyDir.equals(uploadDir)) {
			collectFileNames(legacyDir, names);
		}
		return names.stream().sorted().toList();
	}

	/**
	 * Resolves a stored media URL to a file, checking the current upload directory first
	 * and then the legacy (pre-rename) directory. Returns {@code null} for a null URL,
	 * otherwise the first existing location (or the current-directory path when the file
	 * is found in neither).
	 */
	private Path resolveFile(String fileUrl) {
		if (fileUrl == null) {
			return null;
		}
		String fileName = fileUrl.substring(fileUrl.lastIndexOf('/') + 1);
		Path current = Paths.get(uploadDir, fileName);
		if (Files.exists(current)) {
			return current;
		}
		if (!legacyDir.equals(uploadDir)) {
			Path legacy = Paths.get(legacyDir, fileName);
			if (Files.exists(legacy)) {
				return legacy;
			}
		}
		return current;
	}

	private void collectFileNames(String dir, Set<String> out) {
		Path path = Paths.get(dir);
		if (!Files.isDirectory(path)) {
			return;
		}
		try (Stream<Path> stream = Files.list(path)) {
			stream.filter(Files::isRegularFile).map(p -> p.getFileName().toString()).forEach(out::add);
		}
		catch (IOException e) {
			log.warn("Failed to list upload directory '{}': {}", dir, e.getMessage());
		}
	}

	/** Lower-cases the extension and whitelists it; returns "" when unknown or absent. */
	private static String sanitizeExtension(String filename) {
		if (filename == null || filename.lastIndexOf('.') == -1) {
			return "";
		}
		String ext = filename.substring(filename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
		return ALLOWED_EXTENSIONS.contains(ext) ? ext : "";
	}

}

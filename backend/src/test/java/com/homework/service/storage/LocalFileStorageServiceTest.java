package com.homework.service.storage;

import com.homework.config.StorageProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for the local-disk {@link FileStorageService} implementation: files must be
 * stored under the configured directory with safe names.
 */
class LocalFileStorageServiceTest {

	@TempDir
	Path tempDir;

	private LocalFileStorageService storageFor(Path dir) {
		StorageProperties props = new StorageProperties();
		props.setUploadDir(dir.toString());
		return new LocalFileStorageService(props);
	}

	@Test
	void storeWritesFileWithLowercasedExtension() throws Exception {
		LocalFileStorageService storage = storageFor(tempDir);
		String url = storage.store(new ByteArrayInputStream(new byte[] { 1, 2, 3 }), "photo.PNG");

		String fileName = url.substring(url.lastIndexOf('/') + 1);
		assertTrue(fileName.endsWith(".png"), "expected lower-cased extension, got: " + fileName);
		byte[] onDisk = Files.readAllBytes(tempDir.resolve(fileName));
		assertArrayEquals(new byte[] { 1, 2, 3 }, onDisk);
	}

	@Test
	void unknownExtensionIsDroppedFromStoredName() throws Exception {
		LocalFileStorageService storage = storageFor(tempDir);
		String url = storage.store(new ByteArrayInputStream(new byte[] { 1 }), "payload.exe");
		assertFalse(url.contains(".exe"), "non-whitelisted extension must not be kept: " + url);
	}

	@Test
	void documentExtensionIsPreservedInStoredName() throws Exception {
		LocalFileStorageService storage = storageFor(tempDir);
		String url = storage.store(new ByteArrayInputStream(new byte[] { 1 }), "report.DOCX");

		String fileName = url.substring(url.lastIndexOf('/') + 1);
		assertTrue(fileName.endsWith(".docx"), "expected lower-cased docx extension, got: " + fileName);
	}

	@Test
	void archiveExtensionIsPreservedInStoredName() throws Exception {
		LocalFileStorageService storage = storageFor(tempDir);
		String url = storage.store(new ByteArrayInputStream(new byte[] { 1 }), "backup.zip");

		String fileName = url.substring(url.lastIndexOf('/') + 1);
		assertTrue(fileName.endsWith(".zip"), "expected zip extension, got: " + fileName);
	}

	@Test
	void deleteRemovesStoredFile() throws Exception {
		LocalFileStorageService storage = storageFor(tempDir);
		String url = storage.store(new ByteArrayInputStream(new byte[] { 1 }), "a.png");
		String fileName = url.substring(url.lastIndexOf('/') + 1);

		assertTrue(Files.exists(tempDir.resolve(fileName)));
		assertTrue(storage.delete(url));
		assertFalse(Files.exists(tempDir.resolve(fileName)));
	}

	@Test
	void existsReflectsFilePresence() throws Exception {
		LocalFileStorageService storage = storageFor(tempDir);
		String url = storage.store(new ByteArrayInputStream(new byte[] { 1 }), "a.png");

		assertTrue(storage.exists(url));
		assertTrue(storage.delete(url));
		assertFalse(storage.exists(url));
		assertFalse(storage.exists(null));
	}

	@Test
	void listStoredFileNamesReturnsStoredBasenamesSorted() throws Exception {
		LocalFileStorageService storage = storageFor(tempDir);
		storage.store(new ByteArrayInputStream(new byte[] { 1 }), "b.png");
		storage.store(new ByteArrayInputStream(new byte[] { 1 }), "a.png");

		List<String> names = storage.listStoredFileNames();
		assertEquals(2, names.size());
		assertEquals(names.stream().sorted().toList(), names, "expected a sorted file list");
	}

}

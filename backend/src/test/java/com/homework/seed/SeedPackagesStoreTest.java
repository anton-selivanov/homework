package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.config.SeedPackagesProperties;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The seeder store: first-boot provisioning of the built-in seeders, import/save,
 * list/get/export/delete, and the safe-id guard (a path traversal is rejected).
 */
class SeedPackagesStoreTest {

	private final ObjectMapper mapper = new ObjectMapper();

	@TempDir
	Path dir;

	private Path publicFolder() {
		return dir.resolve("public");
	}

	private Path privateFolder() {
		return dir.resolve("private");
	}

	private SeedPackagesStore store() {
		SeedPackagesProperties properties = new SeedPackagesProperties();
		properties.setPublicDir(publicFolder().toString());
		properties.setPrivateDir(privateFolder().toString());
		return new SeedPackagesStore(properties, mapper);
	}

	@Test
	void provisionsTheBuiltInSeedersOnFirstBoot() {
		List<String> ids = store().list().stream().map(SeedPackage::id).sorted().toList();

		assertTrue(ids.containsAll(
				List.of("example", "math-quiz", "english-quiz", "user-guide", "admin-guide", "developer-guide")),
				"the built-in seeders are provisioned into the directory: " + ids);
	}

	@Test
	void aGuideSeederDeserializesWithItsBook() {
		SeedPackage guide = store().get("user-guide");

		assertNotNull(guide.data(), "the guide package read (not skipped as unreadable)");
		assertNotNull(guide.data().book(), "the guide carries a linked book");
		assertEquals("User Guide", guide.data().book().subject().name());
		assertEquals("admin", guide.data().book().authorUsername());
		assertTrue(guide.data().book().pages().size() >= 2, "the guide has multiple linked pages");
		assertTrue(guide.data().book().pages().stream().allMatch(p -> p.token() != null && p.body() != null),
				"every guide page has a token and a body");
	}

	@Test
	void savesAndReadsBackASeeder() {
		SeedPackagesStore store = store();
		store.save(new SeedPackage("custom", "Custom", "a custom seeder", null));

		SeedPackage read = store.get("custom");
		assertEquals("custom", read.id());
		assertEquals("Custom", read.name());
	}

	@Test
	void deleteRemovesTheSeeder() {
		SeedPackagesStore store = store();
		store.save(new SeedPackage("custom", "Custom", "d", null));

		store.delete("custom");

		assertThrows(ResourceNotFoundException.class, () -> store.get("custom"));
	}

	@Test
	void exportReturnsTheSeederJson() {
		byte[] bytes = store().export("example");

		assertNotNull(bytes);
		assertTrue(new String(bytes).contains("example"), "the export is the seeder's JSON");
	}

	@Test
	void rejectsAnUnsafeSeederId() {
		assertThrows(BadRequestException.class, () -> store().get("../evil"));
		assertThrows(BadRequestException.class, () -> store().save(new SeedPackage("../evil", "x", "y", null)));
	}

	@Test
	void exportsAPackagedSeederAsZip() {
		byte[] zip = store().export("user-guide");

		assertTrue(zip.length >= 4 && (zip[0] & 0xff) == 0x50 && (zip[1] & 0xff) == 0x4b,
				"export of a packaged seeder is a zip archive");
		Set<String> names = zipEntryNames(zip);
		assertTrue(names.contains("package.json"), "the archive carries the package.json: " + names);
		assertTrue(names.contains("media/login.png"), "the archive carries a media file: " + names);
	}

	@Test
	void importUnpacksASeederArchiveIntoADirectory() {
		SeedPackagesStore store = store();
		byte[] zip = buildZip(Map.entry("package.json", json(new SeedPackage("zipdemo", "Zip demo", "d", null))),
				Map.entry("media/a.png", new byte[] { 1, 2, 3 }));

		SeedPackage imported = store.importBytes(zip);

		assertEquals("zipdemo", imported.id());
		assertTrue(Files.isDirectory(privateFolder().resolve("zipdemo")), "a zip import unpacks into a directory");
		assertTrue(Files.isRegularFile(privateFolder().resolve("zipdemo").resolve("package.json")));
		assertArrayEquals(new byte[] { 1, 2, 3 },
				readAll(privateFolder().resolve("zipdemo").resolve("media").resolve("a.png")));
	}

	@Test
	void aNewSeederDefaultsToPrivateAndCanMoveToPublic() {
		SeedPackagesStore store = store();
		SeedPackage pkg = new SeedPackage("mover", "Mover", "d", null);
		store.save(pkg, privateFolder()); // start in the private folder
		assertEquals("private", store.scope("mover"));

		store.move("mover", "public");
		assertEquals("public", store.scope("mover"));
		assertTrue(Files.isRegularFile(publicFolder().resolve("mover.json")),
				"the move carries the seeder into the public folder");
	}

	@Test
	void savingBackKeepsASeederInItsFolder() {
		SeedPackagesStore store = store();
		SeedPackage pkg = new SeedPackage("pub", "Pub", "d", null);
		store.save(pkg, publicFolder()); // start in the public folder
		assertEquals("public", store.scope("pub"));

		// a plain re-save (the capture path) must not relocate it to the private folder
		store.save(pkg);
		assertEquals("public", store.scope("pub"));
		assertTrue(Files.isRegularFile(publicFolder().resolve("pub.json")),
				"a re-save of a public seeder stays public");
	}

	private Set<String> zipEntryNames(byte[] zip) {
		Set<String> names = new LinkedHashSet<>();
		try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zip))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				names.add(entry.getName());
			}
		}
		catch (IOException e) {
			throw new RuntimeException(e);
		}
		return names;
	}

	private byte[] buildZip(Map.Entry<String, byte[]>... entries) {
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		try (ZipOutputStream zos = new ZipOutputStream(bos)) {
			for (Map.Entry<String, byte[]> e : entries) {
				zos.putNextEntry(new ZipEntry(e.getKey()));
				zos.write(e.getValue());
				zos.closeEntry();
			}
		}
		catch (IOException e) {
			throw new RuntimeException(e);
		}
		return bos.toByteArray();
	}

	private byte[] json(Object value) {
		try {
			return mapper.writeValueAsBytes(value);
		}
		catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private byte[] readAll(Path path) {
		try {
			return Files.readAllBytes(path);
		}
		catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

}

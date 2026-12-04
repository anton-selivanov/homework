package com.homework.seed;

import com.homework.exception.BadRequestException;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * The seeder archive / file-tree helpers, pulled out of {@link SeedPackagesStore} so the
 * store keeps only seed-package semantics. Three families, all pure file I/O (no Spring,
 * no seed rules):
 *
 * <ul>
 * <li><b>Zip pack / unpack</b> — the export/import archive format: a packaged seeder
 * directory (its {@code package.json} + media files) packed into a zip, and an uploaded
 * zip unpacked back into a directory (unsafe entry paths are rejected);</li>
 * <li><b>Tree move / copy / delete</b> — the directory recursion both flows share;
 * and</li>
 * <li><b>Classpath provisioning copy</b> — the first-boot "copy the built-in template
 * into the store directory" step.</li>
 * </ul>
 */
final class SeedZipArchive {

	private SeedZipArchive() {
	}

	// ------------------------------------------------------------------
	// Zip pack / unpack (the export/import archive format)
	// ------------------------------------------------------------------

	/** True when the bytes begin with the zip local-file-header magic (PK..). */
	static boolean isZip(byte[] body) {
		return body.length >= 4 && (body[0] & 0xff) == 0x50 && (body[1] & 0xff) == 0x4b && (body[2] & 0xff) == 0x03
				&& (body[3] & 0xff) == 0x04;
	}

	/**
	 * Unpacks a zip into a fresh temp directory (under {@code baseDir}, so a later move
	 * is local). Unsafe entry paths (absolute, or escaping the temp dir) abort and clean
	 * up.
	 */
	static Path unpackZip(byte[] body, Path baseDir) {
		Path tmp;
		try {
			tmp = Files.createTempDirectory(baseDir, "import-");
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to create the import directory", e);
		}
		try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(body))) {
			ZipEntry entry;
			while ((entry = zis.getNextEntry()) != null) {
				if (entry.isDirectory()) {
					continue;
				}
				String name = entry.getName().replace('\\', '/');
				if (name.isEmpty() || name.startsWith("/") || name.contains("..")) {
					deleteTree(tmp);
					throw new BadRequestException("The archive contains an unsafe path: " + name);
				}
				Path target = tmp.resolve(name).normalize();
				if (!target.startsWith(tmp)) {
					deleteTree(tmp);
					throw new BadRequestException("The archive contains an unsafe path: " + name);
				}
				if (target.getParent() != null) {
					Files.createDirectories(target.getParent());
				}
				try (OutputStream out = Files.newOutputStream(target, StandardOpenOption.CREATE,
						StandardOpenOption.TRUNCATE_EXISTING)) {
					byte[] buffer = new byte[8192];
					int len;
					while ((len = zis.read(buffer)) != -1) {
						out.write(buffer, 0, len);
					}
				}
			}
		}
		catch (BadRequestException | UncheckedIOException e) {
			deleteTree(tmp);
			throw e;
		}
		catch (IOException e) {
			deleteTree(tmp);
			throw new UncheckedIOException("Failed to unpack the seeder archive", e);
		}
		return tmp;
	}

	/** Packs a seeder directory (its {@code package.json} + media files) into a zip. */
	static byte[] packZip(Path pkgDir) {
		List<Path> files;
		try (Stream<Path> stream = Files.walk(pkgDir)) {
			files = stream.filter(Files::isRegularFile).sorted().toList();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to list " + pkgDir, e);
		}
		ByteArrayOutputStream bos = new ByteArrayOutputStream();
		try (ZipOutputStream zos = new ZipOutputStream(bos)) {
			for (Path file : files) {
				addZipEntry(zos, file, pkgDir.relativize(file).toString().replace('\\', '/'));
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to pack the seeder archive", e);
		}
		return bos.toByteArray();
	}

	private static void addZipEntry(ZipOutputStream zos, Path file, String name) {
		try {
			zos.putNextEntry(new ZipEntry(name));
			try (InputStream in = Files.newInputStream(file)) {
				byte[] buffer = new byte[8192];
				int len;
				while ((len = in.read(buffer)) != -1) {
					zos.write(buffer, 0, len);
				}
			}
			zos.closeEntry();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to add " + name + " to the archive", e);
		}
	}

	// ------------------------------------------------------------------
	// Tree move / copy / delete
	// ------------------------------------------------------------------

	/** Copies the whole tree ({@code src} → {@code dst}), replacing existing files. */
	static void copyTree(Path src, Path dst) {
		try (Stream<Path> stream = Files.walk(src)) {
			for (Path p : stream.toList()) {
				Path target = dst.resolve(src.relativize(p).toString());
				if (Files.isDirectory(p)) {
					Files.createDirectories(target);
				}
				else {
					if (target.getParent() != null) {
						Files.createDirectories(target.getParent());
					}
					Files.copy(p, target, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to copy " + src + " to " + dst, e);
		}
	}

	/** Deletes the whole tree (a no-op when absent). */
	static void deleteTree(Path path) {
		if (!Files.exists(path)) {
			return;
		}
		try (Stream<Path> stream = Files.walk(path)) {
			for (Path p : stream.sorted(Comparator.reverseOrder()).toList()) {
				Files.delete(p);
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to delete " + path, e);
		}
	}

	/** Moves a tree, falling back to copy-then-delete across devices. */
	static void moveTree(Path src, Path dst) {
		try {
			if (dst.getParent() != null) {
				Files.createDirectories(dst.getParent());
			}
			Files.move(src, dst);
		}
		catch (IOException e) {
			// cross-device fallback (e.g. the temp dir is on another volume): copy then
			// delete
			try {
				copyTree(src, dst);
				deleteTree(src);
			}
			catch (Exception ex) {
				throw new UncheckedIOException("Failed to move " + src + " to " + dst, e);
			}
		}
	}

	// ------------------------------------------------------------------
	// Classpath provisioning copy (first boot: copy the built-in templates into the dir)
	// ------------------------------------------------------------------

	/** Copies one classpath resource (a seeder template) to a file on disk. */
	static void copyResource(Resource resource, Path target) {
		try (InputStream in = resource.getInputStream()) {
			if (target.getParent() != null) {
				Files.createDirectories(target.getParent());
			}
			Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to provision " + target, e);
		}
	}

}

package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.config.SeedPackagesProperties;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The seeder (seed package) store — the single runtime source of seeders, split across
 * two configured folders: the <b>public</b> ones ({@code app.seed.public-dir}, the
 * seeders that may be committed to git and shared) and the <b>private</b> ones
 * ({@code app.seed.private-dir}, the family / credential seeders kept out of git). A
 * seeder is either:
 *
 * <ul>
 * <li>a <b>flat</b> file {@code <id>.json} — a package that carries no media; or
 * <li>a <b>packaged</b> directory {@code <id>/} holding a {@code package.json} plus the
 * package's <b>media as real files</b> (e.g. {@code media/*.png}). This is the on-disk
 * form of the archive: the JSON is readable as-is and its media are real files available
 * to everybody at any time.</li>
 * </ul>
 *
 * <p>
 * The admin lists / runs / drops / exports / imports them (all ADMIN-only, see
 * {@code SeedController}); the create / copy / rename / delete file operations live here
 * but are only reached through {@link SeedAdminService}, which is the single place that
 * pairs them with their audit record. <b>Export</b> packs a packaged seeder into a zip
 * (its {@code package.json} + media files); <b>import</b> unpacks a zip back into a
 * directory. A flat seeder exports as a plain {@code .json}. New / imported seeders
 * default to the <b>private</b> folder; {@link #move} places one in the other. On first
 * boot the built-in seeders ship as classpath templates ({@code seed/public} /
 * {@code seed/private}) and are copied into their matching folder if missing. The zip
 * pack/unpack and the file-tree recursion live in {@link SeedZipArchive} (pure file I/O,
 * no seed semantics).
 *
 * <p>
 * Both folders are outside the served media space, so seeder files are never publicly
 * readable — only this store (behind the ADMIN-only API) touches them.
 */
@Service
@EnableConfigurationProperties(SeedPackagesProperties.class)
public class SeedPackagesStore {

	/** A seeder id is a safe file-name base: lowercase letters, digits, hyphens. */
	private static final Pattern SAFE_ID = Pattern.compile("[a-z0-9][a-z0-9-]*");

	/** Classpath locations of the built-in flat seeder templates (public / private). */
	private static final String BUILTIN_FLAT_PUBLIC = "classpath*:seed/public/*.json";

	private static final String BUILTIN_FLAT_PRIVATE = "classpath*:seed/private/*.json";

	/**
	 * Classpath locations of the built-in packaged seeders (a directory + package.json),
	 * public / private.
	 */
	private static final String BUILTIN_PACKAGED_PUBLIC = "classpath*:seed/public/*/package.json";

	private static final String BUILTIN_PACKAGED_PRIVATE = "classpath*:seed/private/*/package.json";

	/** The package's JSON file name inside a packaged directory. */
	private static final String PACKAGE_NAME = "package.json";

	/** The two seeder scopes (runtime folders) the admin can place a seeder in. */
	public static final String SCOPE_PUBLIC = "public";

	public static final String SCOPE_PRIVATE = "private";

	private static final Logger log = LoggerFactory.getLogger(SeedPackagesStore.class);

	private final Path publicDir;

	private final Path privateDir;

	private final ObjectMapper objectMapper;

	private final PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();

	public SeedPackagesStore(SeedPackagesProperties properties, ObjectMapper objectMapper) {
		this.publicDir = Paths.get(properties.getPublicDir()).toAbsolutePath().normalize();
		this.privateDir = Paths.get(properties.getPrivateDir()).toAbsolutePath().normalize();
		this.objectMapper = objectMapper;
		ensureDir(publicDir);
		ensureDir(privateDir);
		provisionBuiltins();
	}

	// ------------------------------------------------------------------
	// Read
	// ------------------------------------------------------------------

	/**
	 * The seeders present in both folders (flat files + packaged dirs), in id order — the
	 * union of the public and private stores.
	 */
	public List<SeedPackage> list() {
		TreeSet<String> ids = new TreeSet<>();
		ids.addAll(idsIn(publicDir));
		ids.addAll(idsIn(privateDir));
		List<SeedPackage> out = new ArrayList<>(ids.size());
		for (String id : ids) {
			try {
				out.add(get(id));
			}
			catch (ResourceNotFoundException e) {
				log.warn("Skipping unreadable seeder '{}'", id);
			}
		}
		return out;
	}

	/** The seeder ids present in one folder (flat {@code <id>.json} + packaged dirs). */
	private TreeSet<String> idsIn(Path folder) {
		TreeSet<String> ids = new TreeSet<>();
		if (!Files.isDirectory(folder)) {
			return ids;
		}
		try (Stream<Path> stream = Files.list(folder)) {
			for (Path p : stream.toList()) {
				String name = p.getFileName().toString();
				if (Files.isRegularFile(p) && name.endsWith(".json")) {
					ids.add(name.substring(0, name.length() - ".json".length()));
				}
				else if (Files.isDirectory(p) && Files.isRegularFile(p.resolve(PACKAGE_NAME))) {
					ids.add(name);
				}
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to list seeders in " + folder, e);
		}
		return ids;
	}

	/** One seeder by id (flat file or packaged directory); 404 when it is not present. */
	public SeedPackage get(String id) {
		SeedPackage seedPackage = read(packageJson(id));
		if (seedPackage == null) {
			throw new ResourceNotFoundException("Seeder '" + id + "' could not be read");
		}
		return seedPackage;
	}

	// ------------------------------------------------------------------
	// Shape (a flat file vs a packaged directory)
	// ------------------------------------------------------------------

	/**
	 * True when the seeder is a packaged directory (carries media files alongside its
	 * JSON).
	 */
	public boolean isPackaged(String id) {
		return baseDir(id) != null;
	}

	/** The package's base directory (a packaged seeder) or {@code null} (a flat file). */
	public Path baseDir(String id) {
		Path home = homeDir(id);
		if (home == null) {
			return null;
		}
		Path d = home.resolve(id);
		return Files.isDirectory(d) ? d : null;
	}

	// ------------------------------------------------------------------
	// Write
	// ------------------------------------------------------------------

	/**
	 * Creates a fresh empty seeder (a flat file, no data sections) with a generated safe
	 * id and a default visible name — the admin's "New seeder" button.
	 */
	public SeedPackage createNew(String name, String description) {
		return createNew(name, description, SCOPE_PRIVATE);
	}

	/**
	 * Creates a fresh empty seeder (a flat file, no data sections) with a generated safe
	 * id and a default visible name, in the requested scope (default private).
	 */
	public SeedPackage createNew(String name, String description, String scope) {
		// New seeders default to the private folder (real accounts stay out of git); the
		// admin can move one to public later.
		Path folder = dirForScope(scope);
		String safeName = (name == null || name.isBlank()) ? "New seeder" : name.trim();
		String id = nextAvailableId("seeder");
		SeedPackage seedPackage = new SeedPackage(id, safeName, description, SeedData.empty());
		writeFlat(folder, id, seedPackage);
		log.info("Seeder '{}' created (name='{}') in the {} folder", id, safeName,
				folder.equals(publicDir) ? SCOPE_PUBLIC : SCOPE_PRIVATE);
		return seedPackage;
	}

	/**
	 * Duplicates a seeder as a new one (fresh id {@code <id>-copy}, name {@code "<name>
	 * copy"}). A packaged source is copied with its media files. The original is
	 * untouched.
	 */
	public SeedPackage copy(String id) {
		SeedPackage source = get(id);
		Path home = homeDir(id);
		String newId = nextAvailableId(source.id() + "-copy");
		Path srcDir = baseDir(id);
		if (srcDir != null) {
			SeedZipArchive.copyTree(srcDir, home.resolve(newId)); // copies the whole tree
																	// (package.json +
			// media)
		}
		SeedPackage copy = new SeedPackage(newId, source.name() + " copy", source.description(), source.data());
		writePackageJson(srcDir != null ? home.resolve(newId).resolve(PACKAGE_NAME) : home.resolve(newId + ".json"),
				copy); // overwrite with
		// the new id +
		// name
		log.info("Seeder '{}' copied to '{}'", id, newId);
		return copy;
	}

	/**
	 * Renames a seeder's visible {@code name}. The {@code id} (its file/dir name and the
	 * {@code specs.seed} flag key) is left unchanged, so already-seeded rows and any
	 * references are unaffected.
	 */
	public SeedPackage rename(String id, String newName) {
		if (newName == null || newName.isBlank()) {
			throw new BadRequestException("A seeder name must not be blank");
		}
		SeedPackage source = get(id);
		SeedPackage renamed = new SeedPackage(source.id(), newName.trim(), source.description(), source.data());
		writePackageJson(packageJson(id), renamed);
		log.info("Seeder '{}' renamed to '{}'", id, newName.trim());
		return renamed;
	}

	/**
	 * Removes a seeder — a flat file, or a packaged directory together with its media
	 * files (404 when absent).
	 */
	public void delete(String id) {
		validateId(id);
		Path home = homeDir(id);
		if (home == null) {
			throw new ResourceNotFoundException("Seeder '" + id + "' does not exist");
		}
		Path d = home.resolve(id);
		try {
			if (Files.isDirectory(d)) {
				SeedZipArchive.deleteTree(d);
			}
			else {
				Path file = home.resolve(id + ".json");
				if (!Files.isRegularFile(file)) {
					throw new ResourceNotFoundException("Seeder '" + id + "' does not exist");
				}
				Files.delete(file);
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to delete seeder '" + id + "'", e);
		}
	}

	// ------------------------------------------------------------------
	// Import (unpack) / export (pack)
	// ------------------------------------------------------------------

	/**
	 * Imports a seeder from uploaded bytes into the private folder (the default): a
	 * <b>zip</b> is unpacked into a packaged directory (its {@code package.json} + media
	 * files); a <b>JSON</b> body is written as a flat file. Creates or replaces the
	 * seeder named in the package.
	 */
	public SeedPackage importBytes(byte[] body) {
		return importBytes(body, SCOPE_PRIVATE);
	}

	/**
	 * Imports a seeder from uploaded bytes into the given scope: a <b>zip</b> is unpacked
	 * into a packaged directory (its {@code package.json} + media files); a <b>JSON</b>
	 * body is written as a flat file. Creates or replaces the seeder named in the
	 * package.
	 */
	public SeedPackage importBytes(byte[] body, String scope) {
		Path target = dirForScope(scope);
		if (SeedZipArchive.isZip(body)) {
			Path tmp = SeedZipArchive.unpackZip(body, target);
			SeedPackage parsed = read(tmp.resolve(PACKAGE_NAME));
			if (parsed == null || parsed.id() == null || parsed.id().isBlank()) {
				SeedZipArchive.deleteTree(tmp);
				throw new BadRequestException("The archive does not contain a valid package.json with an id");
			}
			validateId(parsed.id());
			Path dest = target.resolve(parsed.id());
			if (Files.exists(dest)) {
				SeedZipArchive.deleteTree(dest); // replace: a flat file or a directory
			}
			SeedZipArchive.moveTree(tmp, dest);
			log.info("Seeder '{}' imported (packaged) into {}", parsed.id(), dest);
			return get(parsed.id());
		}
		SeedPackage seedPackage = parse(body);
		return save(seedPackage, target);
	}

	/**
	 * Exports a seeder's bytes: a packaged one is <b>packed into a zip</b> (its
	 * {@code package.json} + media files); a flat one is returned as its raw JSON.
	 */
	public byte[] export(String id) {
		validateId(id);
		Path home = homeDir(id);
		if (home == null) {
			throw new ResourceNotFoundException("Seeder '" + id + "' does not exist");
		}
		Path d = home.resolve(id);
		if (Files.isDirectory(d)) {
			return SeedZipArchive.packZip(d);
		}
		Path file = home.resolve(id + ".json");
		if (!Files.isRegularFile(file)) {
			throw new ResourceNotFoundException("Seeder '" + id + "' does not exist");
		}
		try {
			return Files.readAllBytes(file);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to export seeder '" + id + "'", e);
		}
	}

	/**
	 * Saves (creates or replaces) a flat seeder file from a parsed package, keeping it in
	 * the folder it already lives in (so capturing a public seeder stays public); a
	 * brand-new id defaults to the private folder.
	 */
	public SeedPackage save(SeedPackage seedPackage) {
		Path existing = homeDir(seedPackage.id());
		return save(seedPackage, existing != null ? existing : privateDir);
	}

	/**
	 * Saves (creates or replaces) a flat seeder file from a parsed package into a folder.
	 */
	public SeedPackage save(SeedPackage seedPackage, Path folder) {
		writeFlat(folder, seedPackage.id(), seedPackage);
		return seedPackage;
	}

	/** Parses a seeder JSON body into a package. */
	public SeedPackage parse(byte[] body) {
		try {
			return objectMapper.readValue(body, SeedPackage.class);
		}
		catch (IOException e) {
			throw new BadRequestException("The seeder file is not valid JSON");
		}
	}

	// ------------------------------------------------------------------
	// Built-in provisioning (first boot: copy the classpath templates into the dir)
	// ------------------------------------------------------------------

	private void provisionBuiltins() {
		// public seeders (the classpath seed/public tree) → the public runtime folder
		provision(BUILTIN_FLAT_PUBLIC, BUILTIN_PACKAGED_PUBLIC, "seed/public", publicDir);
		// private seeders (the classpath seed/private tree) → the private runtime folder
		provision(BUILTIN_FLAT_PRIVATE, BUILTIN_PACKAGED_PRIVATE, "seed/private", privateDir);
	}

	/**
	 * Copies the built-in templates under a classpath prefix into a runtime folder — flat
	 * {@code <id>.json} files and packaged {@code <id>/} directories (package.json +
	 * media). A seeder already present is left untouched (first-boot provisioning).
	 */
	private void provision(String flatPattern, String packagedPattern, String classpathPrefix, Path folder) {
		// flat seeders (a single <id>.json)
		for (Resource resource : getResources(flatPattern)) {
			String name = resource.getFilename();
			if (name == null || !name.endsWith(".json")) {
				continue;
			}
			String id = name.substring(0, name.length() - ".json".length());
			Path target = folder.resolve(id + ".json");
			if (Files.exists(target)) {
				continue;
			}
			SeedZipArchive.copyResource(resource, target);
			log.info("Provisioned built-in seeder '{}' into {}", id, target);
		}
		// packaged seeders (a directory with package.json + media files)
		for (Resource resource : getResources(packagedPattern)) {
			String id = idFromResource(resource);
			Path target = folder.resolve(id);
			if (Files.exists(target.resolve(PACKAGE_NAME))) {
				continue;
			}
			SeedZipArchive.copyResource(resource, target.resolve(PACKAGE_NAME));
			for (Resource media : getResources("classpath*:" + classpathPrefix + "/" + id + "/media/*")) {
				if (media.getFilename() != null) {
					SeedZipArchive.copyResource(media, target.resolve("media").resolve(media.getFilename()));
				}
			}
			log.info("Provisioned packaged seeder '{}' into {}", id, target);
		}
	}

	private Resource[] getResources(String pattern) {
		try {
			return resolver.getResources(pattern);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to discover " + pattern, e);
		}
	}

	/**
	 * The packaged seeder's id, taken from the classpath resource's URL — the path
	 * segment before {@code package.json} (works for a classpath dir and for a jar
	 * entry).
	 */
	private String idFromResource(Resource resource) {
		try {
			String url = resource.getURL().toString();
			int bang = url.indexOf('!');
			String path = bang >= 0 ? url.substring(bang + 1) : url;
			String[] segments = path.replace('\\', '/').split("/");
			if (segments.length < 2 || !PACKAGE_NAME.equals(segments[segments.length - 1])) {
				throw new IOException("cannot resolve the seeder id from " + url);
			}
			return segments[segments.length - 2];
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to resolve the packaged seeder's id", e);
		}
	}

	// ------------------------------------------------------------------
	// Helpers
	// ------------------------------------------------------------------

	private void ensureDir(Path folder) {
		try {
			Files.createDirectories(folder);
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to create the seeder directory " + folder, e);
		}
	}

	/**
	 * The seeder's package.json path (a packaged directory) or its flat file; 404 if
	 * absent.
	 */
	private Path packageJson(String id) {
		validateId(id);
		Path home = homeDir(id);
		if (home == null) {
			throw new ResourceNotFoundException("Seeder '" + id + "' does not exist");
		}
		Path d = home.resolve(id);
		if (Files.isDirectory(d)) {
			Path p = d.resolve(PACKAGE_NAME);
			if (Files.isRegularFile(p)) {
				return p;
			}
			throw new ResourceNotFoundException("Seeder '" + id + "' is missing its " + PACKAGE_NAME);
		}
		Path file = home.resolve(id + ".json");
		if (Files.isRegularFile(file)) {
			return file;
		}
		throw new ResourceNotFoundException("Seeder '" + id + "' does not exist");
	}

	private void writeFlat(Path folder, String id, SeedPackage seedPackage) {
		validateId(id);
		Path file = folder.resolve(id + ".json");
		writePackageJson(file, seedPackage);
		log.info("Seeder '{}' saved to {}", id, file);
	}

	private void writePackageJson(Path jsonPath, SeedPackage seedPackage) {
		try {
			if (jsonPath.getParent() != null) {
				Files.createDirectories(jsonPath.getParent());
			}
			Files.write(jsonPath, objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(seedPackage));
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to write seeder package " + jsonPath, e);
		}
	}

	private SeedPackage read(Path file) {
		try (InputStream in = Files.newInputStream(file)) {
			return objectMapper.readValue(in, SeedPackage.class);
		}
		catch (IOException e) {
			log.warn("Skipping unreadable seeder file {}: {}", file, e.getMessage());
			return null;
		}
	}

	/**
	 * The first id of {@code base} (or {@code base-2}, {@code base-3}, …) not taken (file
	 * or dir) in either folder.
	 */
	private String nextAvailableId(String base) {
		String id = base;
		int n = 2;
		while (exists(id, publicDir) || exists(id, privateDir)) {
			id = base + "-" + n;
			n++;
		}
		return id;
	}

	// ------------------------------------------------------------------
	// Scope (the public / private folder a seeder lives in)
	// ------------------------------------------------------------------

	/**
	 * The scope a seeder currently lives in — {@code "public"} or {@code "private"} — or
	 * {@code null} when the id is not present in either folder.
	 */
	public String scope(String id) {
		Path home = homeDir(id);
		if (home == null) {
			return null;
		}
		return home.equals(publicDir) ? SCOPE_PUBLIC : SCOPE_PRIVATE;
	}

	/**
	 * Moves a seeder to the requested scope (public ↔ private), carrying its media when
	 * it is a packaged directory. A no-op when it is already there; 404 when absent.
	 */
	public SeedPackage move(String id, String targetScope) {
		validateId(id);
		Path source = homeDir(id);
		if (source == null) {
			throw new ResourceNotFoundException("Seeder '" + id + "' does not exist");
		}
		Path target = dirForScope(targetScope);
		if (source.equals(target)) {
			return get(id); // already in the requested folder
		}
		if (exists(id, target)) {
			throw new BadRequestException("A seeder with id '" + id + "' already exists in the "
					+ (target.equals(publicDir) ? SCOPE_PUBLIC : SCOPE_PRIVATE) + " folder");
		}
		// shape-aware: a packaged directory carries its media; a flat seeder moves as
		// <id>.json
		Path from = source.resolve(id);
		Path to = target.resolve(id);
		boolean packaged = Files.isDirectory(from) && Files.isRegularFile(from.resolve(PACKAGE_NAME));
		if (!packaged) {
			from = source.resolve(id + ".json");
			to = target.resolve(id + ".json");
		}
		try {
			Files.createDirectories(target);
			if (packaged) {
				SeedZipArchive.moveTree(from, to);
			}
			else {
				Files.move(from, to);
			}
		}
		catch (IOException e) {
			throw new UncheckedIOException("Failed to move seeder '" + id + "'", e);
		}
		log.info("Seeder '{}' moved to the {} folder", id, dirForScopeName(target));
		return get(id);
	}

	/** The runtime folder for a scope token (blank / unknown → the private folder). */
	private Path dirForScope(String scope) {
		return SCOPE_PUBLIC.equals(normalizeScope(scope)) ? publicDir : privateDir;
	}

	/** The folder's scope name for a log message. */
	private String dirForScopeName(Path folder) {
		return folder.equals(publicDir) ? SCOPE_PUBLIC : SCOPE_PRIVATE;
	}

	/** Normalizes a scope token to {@code public} / {@code private} (blank → private). */
	private String normalizeScope(String scope) {
		if (scope == null || scope.isBlank()) {
			return SCOPE_PRIVATE;
		}
		String s = scope.trim().toLowerCase();
		if (SCOPE_PUBLIC.equals(s) || SCOPE_PRIVATE.equals(s)) {
			return s;
		}
		throw new BadRequestException("A seeder scope must be 'public' or 'private'");
	}

	/**
	 * The folder that holds this seeder id (public first, then private), or {@code null}.
	 */
	private Path homeDir(String id) {
		validateId(id);
		if (exists(id, publicDir)) {
			return publicDir;
		}
		if (exists(id, privateDir)) {
			return privateDir;
		}
		return null;
	}

	/**
	 * True when a seeder with this id exists (a flat file or a packaged dir) in a folder.
	 */
	private boolean exists(String id, Path folder) {
		if (!Files.isDirectory(folder)) {
			return false;
		}
		Path d = folder.resolve(id);
		if (Files.isDirectory(d) && Files.isRegularFile(d.resolve(PACKAGE_NAME))) {
			return true;
		}
		return Files.isRegularFile(folder.resolve(id + ".json"));
	}

	private void validateId(String id) {
		if (id == null || !SAFE_ID.matcher(id).matches()) {
			throw new BadRequestException("A seeder id must be lowercase letters, digits or '-' (e.g. 'example')");
		}
	}

}

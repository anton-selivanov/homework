package com.homework.seed;

import com.homework.carrier.Post;
import com.homework.entity.Media;
import com.homework.repository.MediaRepository;
import com.homework.service.product.ProductMedia;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.storage.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Seeds the media a package carries <b>as real files</b> next to its
 * {@code package.json}. For each {@link SeedData.MediaSeed}, the file (read from the
 * package directory at the seed's package-relative {@code file} path) is written to the
 * media store (a fresh file) and the post whose body references {@code @media:<token>@}
 * has that placeholder resolved to an {@code ![alt](url)} image reference — so a seeded
 * post can carry real pictures the way an uploaded one does (the file is served from the
 * media space and the body points at it).
 *
 * <p>
 * Idempotent: a media seed whose {@code @media:<token>@} placeholder is already resolved
 * (no post still carries it) is skipped, so re-running a package does not re-store the
 * file. Drop needs no media-specific step: when the post is removed the reference goes
 * with it and the {@code MediaIntegrityService} self-heal removes the now-unreferenced
 * file.
 */
@Component
public class MediaSeeder {

	private static final Logger log = LoggerFactory.getLogger(MediaSeeder.class);

	private static final Pattern TOKEN = Pattern.compile("@media:([A-Za-z0-9_-]+)@");

	private final FileStorageService fileStorageService;

	private final MediaRepository mediaRepository;

	private final ProductMedia productMedia;

	private final ProductSource productSource;

	private final ProductWrites productWrites;

	public MediaSeeder(FileStorageService fileStorageService, MediaRepository mediaRepository,
			ProductMedia productMedia, ProductSource productSource, ProductWrites productWrites) {
		this.fileStorageService = fileStorageService;
		this.mediaRepository = mediaRepository;
		this.productMedia = productMedia;
		this.productSource = productSource;
		this.productWrites = productWrites;
	}

	/**
	 * Seeds the given media (idempotent: a token whose placeholder is already resolved is
	 * skipped). {@code packageDir} is the package's base directory the media files are
	 * read from (a flat package has no media, so it may be {@code null}).
	 */
	public void seed(Path packageDir, List<SeedData.MediaSeed> media) {
		if (media == null) {
			return;
		}
		// Read the plain posts once and reuse the in-memory list: a single post may carry
		// several @media:<token>@ markers, and re-reading between writes would let a
		// later
		// write clobber an earlier resolution (a stale read sees the pre-write body).
		List<Post> posts = productSource.plainPosts();
		for (SeedData.MediaSeed seed : media) {
			String marker = "@media:" + seed.token() + "@";
			List<Post> referencing = posts.stream()
				.filter(post -> post.getContent() != null && post.getContent().contains(marker))
				.toList();
			if (referencing.isEmpty()) {
				log.info("Media '{}' already resolved (no post references it) - skipping", seed.token());
				continue;
			}
			Path file = (packageDir != null && seed.file() != null) ? packageDir.resolve(seed.file()).normalize()
					: null;
			if (file == null || !Files.isRegularFile(file)) {
				log.warn("Media '{}' has no file at {} - skipping", seed.token(), file);
				continue;
			}
			byte[] bytes;
			try {
				bytes = Files.readAllBytes(file);
			}
			catch (IOException e) {
				log.warn("Media '{}' file {} could not be read - skipping", seed.token(), file);
				continue;
			}
			String url;
			try {
				url = fileStorageService.store(new ByteArrayInputStream(bytes), basename(seed.file()));
			}
			catch (Exception e) {
				log.warn("Failed to store media '{}' ({}): {}", seed.token(), seed.file(), e.getMessage());
				continue;
			}
			String alt = seed.alt() == null ? "" : seed.alt();
			// A real, ownerless media record (D27): a media row + the product→media edge
			// on
			// each referencing post. The edge is what makes the body's ![alt](url) a
			// valid
			// reference — without it the read-path self-heal prunes it as dangling.
			Media entity = new Media();
			entity.setUrl(url);
			entity.setAltText(alt);
			long mediaId = mediaRepository.save(entity).getId();
			for (Post post : referencing) {
				post.setContent(post.getContent().replace(marker, "![" + alt + "](" + url + ")"));
				productWrites.writePost(post);
				productWrites.ensureRow(post);
				productMedia.addMedia(post.getId(), mediaId);
			}
			log.info("Seeded media '{}' ({} → {}) into {} post(s)", seed.token(), seed.file(), url, referencing.size());
		}
	}

	/**
	 * The file name of a package-relative media path (the part after the last {@code /})
	 * — what is handed to the media store as the suggested file name.
	 */
	private static String basename(String path) {
		if (path == null) {
			return null;
		}
		int i = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
		return i >= 0 ? path.substring(i + 1) : path;
	}

	/**
	 * The media tokens still referenced in a body (the {@link #TOKEN} pattern, group 1).
	 */
	static List<String> tokensIn(String content) {
		var matcher = TOKEN.matcher(content == null ? "" : content);
		List<String> out = new java.util.ArrayList<>();
		while (matcher.find()) {
			out.add(matcher.group(1));
		}
		return out;
	}

}

package com.homework.seed;

import com.homework.carrier.Post;
import com.homework.entity.Media;
import com.homework.repository.MediaRepository;
import com.homework.service.product.ProductMedia;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.storage.FileStorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies {@link MediaSeeder}: a package's media <b>files</b> (read from the package
 * directory, at each seed's package-relative {@code file} path, next to its
 * {@code package.json}) are written to the media store, and every post whose body
 * references {@code @media:<token>@} has that placeholder resolved to an
 * {@code ![alt](url)} image reference — so a seeded page can carry real pictures the way
 * an uploaded one does.
 *
 * <p>
 * Also pins the idempotency and failure rules: a token whose placeholder is already
 * resolved (no post still references it) is skipped, and a media file that is missing
 * from the package is skipped without touching the store.
 */
class MediaSeederTest {

	private static final String STORED_URL = "/uploads/media/abc-123.png";

	/**
	 * The package's base directory — media files are written under {@code media/} here.
	 */
	@TempDir
	Path pkgDir;

	private FileStorageService fileStorageService;

	private MediaRepository mediaRepository;

	private ProductMedia productMedia;

	private ProductSource productSource;

	private ProductWrites productWrites;

	private MediaSeeder seeder;

	private final UUID postId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		fileStorageService = mock(FileStorageService.class);
		mediaRepository = mock(MediaRepository.class);
		productMedia = mock(ProductMedia.class);
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		when(mediaRepository.save(any(Media.class))).thenAnswer(inv -> {
			Media m = inv.getArgument(0);
			m.setId(999L);
			return m;
		});
		seeder = new MediaSeeder(fileStorageService, mediaRepository, productMedia, productSource, productWrites);
	}

	private Post page(String body) {
		Post p = new Post();
		p.setId(postId);
		p.setTitle("A page");
		p.setContent(body);
		return p;
	}

	private void writeMedia(String name, byte[] bytes) {
		try {
			Path target = pkgDir.resolve("media").resolve(name);
			Files.createDirectories(target.getParent());
			Files.write(target, bytes);
		}
		catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	@Test
	void storesMediaAndResolvesThePlaceholder() throws Exception {
		when(productSource.plainPosts()).thenReturn(List.of(page("Intro.\n\n@media:hero@\n\nMore.")));
		when(fileStorageService.store(any(InputStream.class), eq("hero.png"))).thenReturn(STORED_URL);
		writeMedia("hero.png", new byte[] { 1, 2, 3 });

		seeder.seed(pkgDir, List.of(new SeedData.MediaSeed("hero", "media/hero.png", "A hero image")));

		verify(fileStorageService).store(any(InputStream.class), eq("hero.png"));
		ArgumentCaptor<Post> captor = ArgumentCaptor.forClass(Post.class);
		verify(productWrites).writePost(captor.capture());
		assertEquals("Intro.\n\n![A hero image](" + STORED_URL + ")\n\nMore.", captor.getValue().getContent());
	}

	@Test
	void storesOnceButResolvesEveryReferencingPost() throws Exception {
		when(productSource.plainPosts()).thenReturn(List.of(page("A @media:pic@ end"), page("B @media:pic@ end")));
		when(fileStorageService.store(any(InputStream.class), eq("pic.png"))).thenReturn(STORED_URL);
		writeMedia("pic.png", new byte[] { 9 });

		seeder.seed(pkgDir, List.of(new SeedData.MediaSeed("pic", "media/pic.png", null)));

		verify(fileStorageService, times(1)).store(any(InputStream.class), eq("pic.png"));
		verify(productWrites, times(2)).writePost(any(Post.class));
	}

	@Test
	void skipsWhenThePlaceholderIsAlreadyResolved() throws Exception {
		when(productSource.plainPosts()).thenReturn(List.of(page("![alt](" + STORED_URL + ")")));
		writeMedia("hero.png", new byte[] { 1 });
		seeder.seed(pkgDir, List.of(new SeedData.MediaSeed("hero", "media/hero.png", "A")));
		verify(fileStorageService, never()).store(any(InputStream.class), any());
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void skipsWhenTheMediaFileIsMissing() throws Exception {
		when(productSource.plainPosts()).thenReturn(List.of(page("@media:hero@")));
		// no media file is written to the package directory
		seeder.seed(pkgDir, List.of(new SeedData.MediaSeed("hero", "media/hero.png", "A")));
		verify(fileStorageService, never()).store(any(InputStream.class), any());
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void resolvesEveryMarkerInOnePostInAStableOrder() throws Exception {
		// plainPosts() simulates a stale DB read: every call returns a fresh post holding
		// the
		// ORIGINAL body. A per-token loop that re-reads between writes would clobber an
		// earlier
		// resolution; the seeder must resolve all of one post's markers (the last write
		// must not
		// lose the first).
		String originalBody = "Intro. @media:a@ and @media:b@ end.";
		when(productSource.plainPosts()).thenAnswer(invocation -> List.of(page(originalBody)));
		when(fileStorageService.store(any(InputStream.class), eq("a.png"))).thenReturn("/u/a.png");
		when(fileStorageService.store(any(InputStream.class), eq("b.png"))).thenReturn("/u/b.png");
		writeMedia("a.png", new byte[] { 1 });
		writeMedia("b.png", new byte[] { 2 });

		seeder.seed(pkgDir, List.of(new SeedData.MediaSeed("a", "media/a.png", "A"),
				new SeedData.MediaSeed("b", "media/b.png", "B")));

		ArgumentCaptor<Post> captor = ArgumentCaptor.forClass(Post.class);
		verify(productWrites, atLeastOnce()).writePost(captor.capture());
		// captor.getValue() is the last write — the final state of the post.
		String content = captor.getValue().getContent();
		assertTrue(content.contains("![A](/u/a.png)"));
		assertTrue(content.contains("![B](/u/b.png)"));
		assertTrue(content.indexOf("@media:") == -1);
	}

	@Test
	void tokensInExtractsTheMarkers() {
		assertEquals(List.of("hero", "two_words"), MediaSeeder.tokensIn("x @media:hero@ y @media:two_words@ z"));
	}

}

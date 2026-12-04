package com.homework.seed;

import com.homework.carrier.Post;
import java.util.UUID;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Seeds the "book" — a set of interlinked posts that read in a fixed order (cover →
 * contents → the chapters) and each carry a {@code ← Prev · Contents · Next →} navigation
 * block written with the app's markdown smart links ({@code [label](/posts/<id>)}).
 *
 * <p>
 * Smart links reference another post by its numeric id, which the database assigns at
 * creation time, so the body cannot be written with final links until every page exists.
 * This seeder therefore works in two passes:
 *
 * <ol>
 * <li>Create each page if it is missing (idempotent by title, exactly like
 * {@link PostSeeder}); the body is stored verbatim, still carrying its {@code @TOKEN@}
 * placeholders.</li>
 * <li>Resolve those placeholders to {@code /posts/<id>} using the ids captured in pass
 * one — but <em>only</em> for a body that still contains a placeholder. Once a page has
 * been resolved (or the user has edited it) it is never rewritten, so a user's edits to
 * the book survive a restart.</li>
 * </ol>
 *
 * <p>
 * Data lives in a seeder's package under the {@code book} key (see
 * {@link SeedData.BookSeed}); this class owns the linking rule.
 */
@Component
public class BookSeeder {

	private static final Logger log = LoggerFactory.getLogger(BookSeeder.class);

	private final ProductSource productSource;

	private final ProductWrites productWrites;

	private final ProductStore productStore;

	private final PersonRepository personRepository;

	private final PersonUserMapper mapper;

	public BookSeeder(ProductSource productSource, ProductWrites productWrites, ProductStore productStore,
			PersonRepository personRepository, PersonUserMapper mapper) {
		this.productSource = productSource;
		this.productWrites = productWrites;
		this.productStore = productStore;
		this.personRepository = personRepository;
		this.mapper = mapper;
	}

	/** Seeds the given book (a no-op when it is absent). */
	public void seed(SeedData.BookSeed book) {
		if (book == null || book.pages() == null || book.pages().isEmpty()) {
			return;
		}

		User author = personRepository.findByLogin(book.authorUsername()).map(mapper::toUser).orElse(null);
		if (author == null) {
			log.warn("Book author '{}' not found - skipping book seeding", book.authorUsername());
			return;
		}
		UUID subjectId = ensureSubject(book.subject());
		if (subjectId == null) {
			log.warn("Book subject '{}' could not be resolved - skipping book seeding",
					book.subject() == null ? "<null>" : book.subject().name());
			return;
		}

		// Pass 1 — make sure every page exists and capture its real id. Idempotency is
		// a title scan over plain posts.
		Map<String, Post> byTitle = productSource.plainPosts()
			.stream()
			.collect(java.util.stream.Collectors.toMap(Post::getTitle, p -> p, (a, b) -> a));
		Map<String, Post> byToken = new LinkedHashMap<>();
		int created = 0;
		for (SeedData.BookPage page : book.pages()) {
			Post existing = byTitle.get(page.title());
			Post post;
			if (existing != null) {
				post = existing;
			}
			else {
				post = new Post();
				post.setId(productWrites.nextPostId());
				post.setTitle(page.title());
				post.setContent(page.body());
				post.setAuthorId(author.getId());
				post.setSubjectId(subjectId);
				Instant now = Instant.now();
				post.setCreatedAt(now);
				post.setUpdatedAt(now);
				productWrites.writePost(post);
				created++;
				log.info("Created book page '{}' (id={})", page.title(), post.getId());
			}
			byToken.put(page.token(), post);
		}

		// Pass 2 — turn the @TOKEN@ placeholders into /posts/<id> smart links, only for
		// bodies that still carry them.
		Map<String, UUID> ids = new LinkedHashMap<>();
		byToken.forEach((token, post) -> ids.put(token, post.getId()));
		int resolved = 0;
		for (SeedData.BookPage page : book.pages()) {
			Post post = byToken.get(page.token());
			String stored = post.getContent();
			if (!containsPlaceholder(stored, ids)) {
				continue;
			}
			post.setContent(resolvePlaceholders(stored, ids));
			// The product row is the write.
			post.setUpdatedAt(Instant.now());
			productWrites.writePost(post);
			resolved++;
			log.info("Resolved book links on '{}' (id={})", page.title(), post.getId());
		}

		log.info("Book seeded: {} created, {} links resolved; links={}", created, resolved, ids);
	}

	/**
	 * True when the stored body still holds at least one {@code @TOKEN@} placeholder to
	 * resolve.
	 */
	private boolean containsPlaceholder(String content, Map<String, UUID> ids) {
		if (content == null) {
			return false;
		}
		for (String token : ids.keySet()) {
			if (content.contains("@" + token + "@")) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Replaces every {@code @TOKEN@} with a post smart-link path ({@code /posts/<id>}).
	 */
	private String resolvePlaceholders(String body, Map<String, UUID> ids) {
		if (body == null) {
			return null;
		}
		String out = body;
		for (Map.Entry<String, UUID> entry : ids.entrySet()) {
			UUID id = entry.getValue();
			if (id != null) {
				out = out.replace("@" + entry.getKey() + "@", "/posts/" + id);
			}
		}
		return out;
	}

	/** Ensure the book's subject exists (create-only) and return its id. */
	private UUID ensureSubject(SeedData.SubjectSeed seed) {
		if (seed == null) {
			return null;
		}
		// Product-primary: resolve the subject product row by name, else create it — a
		// fresh
		// product id, the row written straight to product (the shared upsert).
		UUID existing = productStore.subjectIdByName(seed.name());
		if (existing != null) {
			return existing;
		}
		UUID id = productWrites.nextSubjectId();
		productStore.upsertSubjectRow(new ProductStore.SubjectUpsert(id, seed.name(), seed.description(),
				seed.orderNumber(), seed.color(), false));
		log.info("Created book subject '{}' (id={})", seed.name(), id);
		return id;
	}

}

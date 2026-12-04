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
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Seeds the sample posts (idempotent: existing posts with the same title are skipped).
 * Runs after {@link UserSeeder} and {@link SubjectSeeder} so authors and subjects exist.
 * The post's UUID id is a fresh UUID and the {@code ["post"]} product row is the write.
 */
@Component
public class PostSeeder {

	private static final Logger log = LoggerFactory.getLogger(PostSeeder.class);

	private final ProductSource productSource;

	private final ProductWrites productWrites;

	private final ProductStore productStore;

	private final PersonRepository personRepository;

	private final PersonUserMapper mapper;

	public PostSeeder(ProductSource productSource, ProductWrites productWrites, ProductStore productStore,
			PersonRepository personRepository, PersonUserMapper mapper) {
		this.productSource = productSource;
		this.productWrites = productWrites;
		this.productStore = productStore;
		this.personRepository = personRepository;
		this.mapper = mapper;
	}

	/** Seeds the given posts (idempotent: an existing title is skipped). */
	public void seed(List<SeedData.PostSeed> posts) {
		if (posts == null) {
			return;
		}
		int created = 0;
		// Idempotency: the seeded posts are plain posts, so scan plainPosts() for a
		// title match.
		Set<String> existingTitles = productSource.plainPosts()
			.stream()
			.map(Post::getTitle)
			.collect(Collectors.toSet());
		for (SeedData.PostSeed seed : posts) {
			if (existingTitles.contains(seed.title())) {
				log.info("Post '{}' already exists - skipping", seed.title());
				continue;
			}
			User author = personRepository.findByLogin(seed.authorUsername()).map(mapper::toUser).orElse(null);
			if (author == null) {
				log.warn("Author '{}' not found for post '{}' - skipping", seed.authorUsername(), seed.title());
				continue;
			}
			// The subject is a product row, resolved by name.
			UUID subjectId = productStore.subjectIdByName(seed.subjectName());

			Post post = new Post();
			post.setId(productWrites.nextPostId());
			post.setTitle(seed.title());
			post.setContent(seed.content());
			post.setAuthorId(author.getId());
			post.setSubjectId(subjectId);
			Instant now = Instant.now();
			post.setCreatedAt(now);
			post.setUpdatedAt(now);
			productWrites.writePost(post);
			created++;
			log.info("Created post '{}' (id={}, author={})", seed.title(), post.getId(), author.getUsername());
		}
		log.info("Posts seeded: {} created", created);
	}

}

package com.homework.seed;

import com.homework.carrier.Post;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.util.markdown.ReGrammar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Seeds comments — plain posts whose body <em>starts</em> with a {@code [Re](...)} link
 * to their parent entity (see {@link ReGrammar}). A comment on a content post points at
 * that post; a reply points at another (earlier) seeded comment. Runs after
 * {@link PostSeeder} (and the other content seeders) so the parents exist.
 *
 * <p>
 * Idempotent by title: an existing comment post (same title) is skipped.
 */
@Component
public class CommentSeeder {

	private static final Logger log = LoggerFactory.getLogger(CommentSeeder.class);

	private final ProductSource productSource;

	private final ProductWrites productWrites;

	private final PersonRepository personRepository;

	private final PersonUserMapper mapper;

	public CommentSeeder(ProductSource productSource, ProductWrites productWrites, PersonRepository personRepository,
			PersonUserMapper mapper) {
		this.productSource = productSource;
		this.productWrites = productWrites;
		this.personRepository = personRepository;
		this.mapper = mapper;
	}

	/** Seeds the given comments (idempotent: an existing title is skipped). */
	public void seed(List<SeedData.CommentSeed> comments) {
		if (comments == null || comments.isEmpty()) {
			return;
		}
		// Every plain post's title → id, so a comment's parent (a content post or an
		// earlier seeded comment) is resolvable by title.
		Map<String, UUID> titleToId = new HashMap<>();
		for (Post post : productSource.plainPosts()) {
			titleToId.putIfAbsent(post.getTitle(), post.getId());
		}
		int created = 0;
		for (SeedData.CommentSeed comment : comments) {
			if (titleToId.containsKey(comment.title())) {
				log.info("Comment '{}' already exists - skipping", comment.title());
				continue;
			}
			UUID parentId = titleToId.get(comment.parentTitle());
			if (parentId == null) {
				log.warn("Comment '{}' parent '{}' not found - skipping", comment.title(), comment.parentTitle());
				continue;
			}
			User author = personRepository.findByLogin(comment.authorUsername()).map(mapper::toUser).orElse(null);
			if (author == null) {
				log.warn("Comment '{}' author '{}' not found - skipping", comment.title(), comment.authorUsername());
				continue;
			}
			Post post = new Post();
			post.setId(productWrites.nextPostId());
			post.setTitle(comment.title());
			// A comment is a plain post whose body begins with the [Re](...) link to the
			// parent (ReGrammar), then the comment text.
			post.setContent(ReGrammar.reLinkFor(Kind.POST, parentId) + "\n\n" + comment.body());
			post.setAuthorId(author.getId());
			Instant now = Instant.now();
			post.setCreatedAt(now);
			post.setUpdatedAt(now);
			productWrites.writePost(post);
			titleToId.put(comment.title(), post.getId());
			created++;
			log.info("Created comment '{}' (id={}, on={})", comment.title(), post.getId(), parentId);
		}
		log.info("Comments seeded: {} created", created);
	}

}

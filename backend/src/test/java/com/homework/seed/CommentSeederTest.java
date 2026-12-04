package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Post;
import com.homework.entity.Person;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.util.markdown.CrossLinks.Kind;
import com.homework.util.markdown.ReGrammar;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies comment seeding: a comment post is created only when its parent (resolved by
 * title) and its author both exist, and its body <em>starts</em> with the
 * {@code [Re](/posts/<parentId>)} link that marks it as a comment (see
 * {@link ReGrammar}).
 */
class CommentSeederTest {

	private ProductSource productSource;

	private ProductWrites productWrites;

	private PersonRepository personRepository;

	private PersonUserMapper mapper;

	private CommentSeeder seeder;

	private final UUID parentId = UUID.randomUUID();

	private final UUID newCommentId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		personRepository = mock(PersonRepository.class);
		mapper = new PersonUserMapper(new ObjectMapper());
		seeder = new CommentSeeder(productSource, productWrites, personRepository, mapper);
		// The comment's parent: an existing post with a known id.
		Post parent = new Post();
		parent.setId(parentId);
		parent.setTitle("What is a verb?");
		when(productSource.plainPosts()).thenReturn(List.of(parent));
		when(productWrites.nextPostId()).thenReturn(newCommentId);
	}

	private List<SeedData.CommentSeed> comments() {
		return List
			.of(new SeedData.CommentSeed("Note on verbs", "What is a verb?", "Carol", "A verb is an action word."));
	}

	private void stubAuthor(String username) {
		Person author = new Person();
		author.setId(7L);
		author.setName("{\"login\":\"" + username + "\"}");
		when(personRepository.findByLogin(username)).thenReturn(Optional.of(author));
	}

	@Test
	void createsCommentLinkedToItsParent() {
		stubAuthor("Carol");

		seeder.seed(comments());

		ArgumentCaptor<Post> captor = ArgumentCaptor.forClass(Post.class);
		verify(productWrites).writePost(captor.capture());
		Post comment = captor.getValue();
		assertEquals(newCommentId, comment.getId());
		assertEquals("Note on verbs", comment.getTitle());
		assertEquals(Long.valueOf(7L), comment.getAuthorId());
		// The body starts with the [Re](...) link to the parent, then the comment text.
		assertTrue(comment.getContent().startsWith(ReGrammar.reLinkFor(Kind.POST, parentId)),
				"expected the [Re] link to the parent, got: " + comment.getContent());
		assertTrue(comment.getContent().contains("A verb is an action word."));
	}

	@Test
	void skipsCommentWhenItsParentIsMissing() {
		stubAuthor("Carol");
		when(productSource.plainPosts()).thenReturn(List.of());

		seeder.seed(comments());

		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void skipsCommentWhenTitleAlreadyExists() {
		stubAuthor("Carol");
		Post existing = new Post();
		existing.setTitle("Note on verbs");
		when(productSource.plainPosts()).thenReturn(List.of(existing));

		seeder.seed(comments());

		verify(productWrites, never()).writePost(any(Post.class));
	}

}

package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.entity.Person;
import com.homework.carrier.Post;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies post seeding: a post is created only when its title is new, its author and
 * subject both resolve, and the resolved ids are stored. Product-primary (6.1 slice 17):
 * the id comes from the {@code post_id_seq} sequence and the write goes through
 * {@code ProductWrites}.
 */
class PostSeederTest {

	private ProductSource productSource;

	private ProductWrites productWrites;

	private ProductStore productStore;

	private PersonRepository personRepository;

	private PersonUserMapper mapper;

	private PostSeeder seeder;

	private List<SeedData.PostSeed> posts;

	private final UUID newPostId = UUID.randomUUID();

	private final UUID mathSubjectId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		productStore = mock(ProductStore.class);
		personRepository = mock(PersonRepository.class);
		mapper = new PersonUserMapper(new ObjectMapper());
		posts = List.of(new SeedData.PostSeed("Homework", "do it", "Math", "Carol"));
		when(productSource.plainPosts()).thenReturn(List.of());
		when(productWrites.nextPostId()).thenReturn(newPostId);
		seeder = new PostSeeder(productSource, productWrites, productStore, personRepository, mapper);
	}

	@Test
	void createsPostResolvingAuthorAndSubject() {
		Person author = new Person();
		author.setId(7L);
		author.setName("{\"login\":\"Carol\"}");
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(author));
		when(productStore.subjectIdByName("Math")).thenReturn(mathSubjectId);

		seeder.seed(posts);

		ArgumentCaptor<Post> captor = ArgumentCaptor.forClass(Post.class);
		verify(productWrites).writePost(captor.capture());
		assertEquals(newPostId, captor.getValue().getId());
		assertEquals("Homework", captor.getValue().getTitle());
		assertEquals(Long.valueOf(7L), captor.getValue().getAuthorId());
		assertEquals(mathSubjectId, captor.getValue().getSubjectId());
	}

	@Test
	void skipsPostWhenTitleAlreadyExists() {
		Post existing = new Post();
		existing.setTitle("Homework");
		when(productSource.plainPosts()).thenReturn(List.of(existing));
		seeder.seed(posts);
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void skipsPostWhenAuthorIsMissing() {
		// the author lookup's default (no row) is the missing-author surface
		seeder.seed(posts);
		verify(productWrites, never()).writePost(any(Post.class));
	}

}

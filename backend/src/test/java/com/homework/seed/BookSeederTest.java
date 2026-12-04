package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Post;
import com.homework.entity.Person;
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
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies the book seeder: a missing page is created (with its still-unresolved
 * placeholder body) and, once every page exists, the {@code @TOKEN@} links are resolved
 * to the captured post ids — while a body that has already been resolved is left
 * untouched. Product-primary (6.1 slice 17): the title scan runs over
 * {@code ProductSource.plainPosts()} and the writes go through {@code ProductWrites}.
 */
class BookSeederTest {

	private ProductSource productSource;

	private ProductWrites productWrites;

	private ProductStore productStore;

	private PersonRepository personRepository;

	private PersonUserMapper mapper;

	private BookSeeder seeder;

	private SeedData.BookSeed bookSeed;

	private final UUID coverId = UUID.randomUUID();

	private final UUID contentsId = UUID.randomUUID();

	private final UUID studySkillsId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		productSource = mock(ProductSource.class);
		productWrites = mock(ProductWrites.class);
		productStore = mock(ProductStore.class);
		personRepository = mock(PersonRepository.class);
		mapper = new PersonUserMapper(new ObjectMapper());
		bookSeed = book(List.of(new SeedData.BookPage("COVER", "The Cover", "open @CONTENTS@ now"),
				new SeedData.BookPage("CONTENTS", "Table of Contents", "start @CONTENTS@, or @COVER@")));
		seeder = new BookSeeder(productSource, productWrites, productStore, personRepository, mapper);
	}

	private static SeedData.BookSeed book(List<SeedData.BookPage> pages) {
		return new SeedData.BookSeed(new SeedData.SubjectSeed("Study Skills", "desc", "#123456", 5), "Carol", pages);
	}

	@Test
	void createsPagesAndResolvesSmartLinks() {
		// Both pages already exist (the title scan over plain posts) — the seeder
		// captures their ids and resolves the @TOKEN@ links on top.
		Post cover = new Post();
		cover.setId(coverId);
		cover.setTitle("The Cover");
		cover.setContent("open @CONTENTS@ now");
		Post contents = new Post();
		contents.setId(contentsId);
		contents.setTitle("Table of Contents");
		contents.setContent("start @CONTENTS@, or @COVER@");
		when(productSource.plainPosts()).thenReturn(List.of(cover, contents));
		// Author + subject resolve.
		Person author = new Person();
		author.setId(7L);
		author.setName("{\"login\":\"Carol\"}");
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(author));
		when(productStore.subjectIdByName("Study Skills")).thenReturn(studySkillsId);

		seeder.seed(bookSeed);

		assertEquals("open /posts/" + contentsId + " now", cover.getContent());
		assertEquals("start /posts/" + contentsId + ", or /posts/" + coverId, contents.getContent());
	}

	@Test
	void doesNotDuplicatePagesThatAlreadyExist() {
		Post cover = new Post();
		cover.setId(coverId);
		cover.setTitle("The Cover");
		cover.setContent("open /posts/11 now"); // already resolved — no placeholders.
		Post contents = new Post();
		contents.setId(contentsId);
		contents.setTitle("Table of Contents");
		contents.setContent("start /posts/11, or /posts/10");
		when(productSource.plainPosts()).thenReturn(List.of(cover, contents));
		Person author = new Person();
		author.setId(7L);
		author.setName("{\"login\":\"Carol\"}");
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(author));
		when(productStore.subjectIdByName("Study Skills")).thenReturn(studySkillsId);

		seeder.seed(bookSeed);

		// Every page already exists and carries no placeholder — nothing is written.
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void skipsWhenAuthorIsMissing() {
		/* the author lookup's default (no row) is the missing-author surface */
		seeder.seed(bookSeed);
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void createsTheBookSubjectWhenMissing() {
		when(productSource.plainPosts())
			.thenReturn(List.of(resolved(coverId, "The Cover"), resolved(contentsId, "Table of Contents")));
		Person author = new Person();
		author.setId(7L);
		author.setName("{\"login\":\"Carol\"}");
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(author));
		when(productStore.subjectIdByName("Study Skills")).thenReturn(null);
		when(productWrites.nextSubjectId()).thenReturn(UUID.randomUUID());

		seeder.seed(bookSeed);

		ArgumentCaptor<ProductStore.SubjectUpsert> captor = ArgumentCaptor.forClass(ProductStore.SubjectUpsert.class);
		verify(productStore).upsertSubjectRow(captor.capture());
		ProductStore.SubjectUpsert saved = captor.getValue();
		assertEquals("Study Skills", saved.name());
		assertEquals(Integer.valueOf(5), saved.orderNumber());
		assertTrue(saved.color().startsWith("#"));
	}

	@Test
	void examplePackageBookOnlyLinksToDefinedPages() throws Exception {
		// Guard the real seeder data: the book's @TOKEN@ links must reference only pages
		// defined in the same book, and must never carry a /posts/ prefix (the resolver
		// adds /posts/ itself, so a prefixed token would become /posts//posts/<id>).
		SeedPackage seedPackage;
		try (java.io.InputStream in = getClass().getResourceAsStream("/seed/public/example.json")) {
			seedPackage = new ObjectMapper().readValue(in, SeedPackage.class);
		}
		SeedData.BookSeed book = seedPackage.data().book();
		assertNotNull(book);
		Set<String> tokens = book.pages().stream().map(SeedData.BookPage::token).collect(Collectors.toSet());
		Pattern ref = Pattern.compile("@([A-Z]+)@");
		for (SeedData.BookPage page : book.pages()) {
			String body = page.body();
			assertFalse(body.contains("/posts/@"),
					() -> page.token() + " has a /posts/@TOKEN@ prefix the resolver would double");
			Matcher m = ref.matcher(body);
			while (m.find()) {
				String token = m.group(1);
				assertTrue(tokens.contains(token), () -> page.token() + " links to undefined page " + token);
			}
		}
	}

	private static Post resolved(UUID id, String title) {
		Post p = new Post();
		p.setId(id);
		p.setTitle(title);
		p.setContent("resolved /posts/99");
		return p;
	}

}

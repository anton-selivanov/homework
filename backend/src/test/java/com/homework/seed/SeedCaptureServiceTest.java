package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.post.PostResponse;
import com.homework.entity.Person;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.audit.AuditService;
import com.homework.service.errand.ErrandService;
import com.homework.service.occasion.OccasionService;
import com.homework.service.post.PostService;
import com.homework.service.product.ProductSource;
import com.homework.service.quiz.QuestionService;
import com.homework.service.quiz.QuizService;
import com.homework.service.subject.SubjectService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies the "bush" capture invariants: adding an entity captures its forward closure
 * (a post pulls in its subject + author), adding is idempotent, and removing an entity
 * prunes the forward-closure members it was the last referrer of — while keeping any that
 * a remaining entity still references.
 */
class SeedCaptureServiceTest {

	private final UUID subjectId = UUID.randomUUID();

	private final UUID postId = UUID.randomUUID();

	private final Long authorId = 7L;

	private PostService postService;

	private SubjectService subjectService;

	private OccasionService occasionService;

	private QuizService quizService;

	private QuestionService questionService;

	private ErrandService errandService;

	private ProductSource productSource;

	private PersonRepository personRepository;

	private SeedPackagesStore seedPackagesStore;

	private SeedCaptureService service;

	@BeforeEach
	void setUp() {
		postService = mock(PostService.class);
		subjectService = mock(SubjectService.class);
		occasionService = mock(OccasionService.class);
		quizService = mock(QuizService.class);
		questionService = mock(QuestionService.class);
		errandService = mock(ErrandService.class);
		productSource = mock(ProductSource.class);
		personRepository = mock(PersonRepository.class);
		seedPackagesStore = mock(SeedPackagesStore.class);
		ObjectMapper objectMapper = new ObjectMapper();
		service = new SeedCaptureService(postService, subjectService, occasionService, quizService, questionService,
				errandService, productSource, personRepository, new PersonUserMapper(objectMapper), seedPackagesStore,
				mock(AuditService.class));
		when(seedPackagesStore.save(any(SeedPackage.class))).thenAnswer(inv -> inv.getArgument(0));
	}

	private void givenSeeder(SeedPackage pkg) {
		when(seedPackagesStore.get("my-seeder")).thenReturn(pkg);
	}

	private SeedPackage blankSeeder() {
		return new SeedPackage("my-seeder", "My seeder", null,
				new SeedData(null, null, null, null, null, null, null, null));
	}

	private PostResponse post(UUID id, String title, String subjectName, String author) {
		return new PostResponse(id, title, "excerpt", "content", subjectId, subjectName, authorId, author,
				Instant.now(), Instant.now(), false, false, null, null, List.of());
	}

	private Person person(String login, String role) {
		Person p = new Person();
		p.setName("{\"login\":\"" + login + "\"}");
		p.setPassword("{\"algorithm\":\"bcrypt\",\"hash\":\"h\"}");
		p.setPermissions("{\"role\":\"" + role + "\",\"active\":true,\"parent\":true}");
		p.setContacts("{\"email\":\"" + login + "@x.com\"}");
		return p;
	}

	private static List<String> names(List<SeedData.SubjectSeed> subjects) {
		return subjects.stream().map(SeedData.SubjectSeed::name).toList();
	}

	@Test
	void addPostCapturesThePostItsSubjectAndItsAuthor() {
		givenSeeder(blankSeeder());
		when(postService.getPostById(postId)).thenReturn(post(postId, "My Post", "Math", "boss"));
		when(personRepository.findByLogin("boss")).thenReturn(Optional.of(person("boss", "editor")));

		SeedData data = service.add("my-seeder", "post", postId.toString(), "My Post").data();

		assertEquals(1, data.posts().size());
		assertEquals("My Post", data.posts().get(0).title());
		assertEquals(List.of("Math"), names(data.subjects()));
		assertEquals(List.of("boss"), data.users().stream().map(SeedData.UserSeed::username).toList());
		assertEquals("EDITOR", data.users().get(0).role());
	}

	@Test
	void addingTheSamePostTwiceIsIdempotent() {
		givenSeeder(blankSeeder());
		when(postService.getPostById(postId)).thenReturn(post(postId, "My Post", "Math", "boss"));
		when(personRepository.findByLogin("boss")).thenReturn(Optional.of(person("boss", "editor")));

		SeedPackage first = service.add("my-seeder", "post", postId.toString(), "My Post");
		givenSeeder(first);
		SeedPackage second = service.add("my-seeder", "post", postId.toString(), "My Post");

		assertEquals(1, second.data().posts().size());
		assertEquals(1, second.data().subjects().size());
		assertEquals(1, second.data().users().size());
	}

	@Test
	void removePostPrunesTheSubjectAndAuthorItAloneReferenced() {
		givenSeeder(blankSeeder());
		when(postService.getPostById(postId)).thenReturn(post(postId, "My Post", "Math", "boss"));
		when(personRepository.findByLogin("boss")).thenReturn(Optional.of(person("boss", "editor")));
		givenSeeder(service.add("my-seeder", "post", postId.toString(), "My Post"));

		SeedData data = service.remove("my-seeder", "post", "My Post").data();

		assertEquals(0, data.posts().size());
		assertTrue(data.subjects().isEmpty());
		assertTrue(data.users().isEmpty());
	}

	@Test
	void removePostKeepsASharedSubjectStillReferenced() {
		givenSeeder(blankSeeder());
		when(postService.getPostById(postId)).thenReturn(post(postId, "Post A", "Math", "boss"));
		when(personRepository.findByLogin("boss")).thenReturn(Optional.of(person("boss", "editor")));
		SeedPackage afterA = service.add("my-seeder", "post", postId.toString(), "Post A");
		givenSeeder(afterA);

		PostResponse postB = post(UUID.randomUUID(), "Post B", "Math", "alice");
		when(postService.getPostById(postB.id())).thenReturn(postB);
		when(personRepository.findByLogin("alice")).thenReturn(Optional.of(person("alice", "reader")));
		SeedPackage afterB = service.add("my-seeder", "post", postB.id().toString(), "Post B");
		givenSeeder(afterB);

		// Removing Post A must keep "Math" (Post B still references it) but drop "boss".
		SeedData data = service.remove("my-seeder", "post", "Post A").data();

		assertEquals(1, data.posts().size());
		assertEquals(List.of("Math"), names(data.subjects()));
		assertEquals(List.of("alice"), data.users().stream().map(SeedData.UserSeed::username).toList());
	}

	@Test
	void membersReturnsThePerKindKeys() {
		givenSeeder(blankSeeder());
		when(postService.getPostById(postId)).thenReturn(post(postId, "My Post", "Math", "boss"));
		when(personRepository.findByLogin("boss")).thenReturn(Optional.of(person("boss", "editor")));
		givenSeeder(service.add("my-seeder", "post", postId.toString(), "My Post"));

		var members = service.members("my-seeder");

		assertEquals(List.of("My Post"), members.posts());
		assertEquals(List.of("Math"), members.subjects());
		assertEquals(List.of("boss"), members.users());
	}

}

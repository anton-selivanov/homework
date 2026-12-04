package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.ErrandTask;
import com.homework.entity.Person;
import com.homework.carrier.Post;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.product.ProductStore;
import com.homework.service.product.ProductSource;
import com.homework.repository.PersonRepository;
import com.homework.seed.errand.ErrandHabitSeeding;
import com.homework.seed.errand.ErrandQuizSeeding;
import com.homework.seed.errand.ErrandTaskSeeding;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.record.HabitStateRecorder;
import com.homework.service.record.SubmitRecorder;
import com.homework.service.record.TaskStateRecorder;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Verifies errand seeding: a SIMPLE errand is created only when its title is new and its
 * owner/assignee/subject resolve, its checklist items are stored, and it is skipped when
 * it already exists or its owner is missing.
 */
class ErrandSeederTest {

	private ErrandSource errandSource;

	private ProductWrites productWrites;

	private AssignmentWrites assignmentWrites;

	private ProductStore productStore;

	private PersonRepository personRepository;

	private PersonUserMapper mapper;

	private ErrandSeeder seeder;

	private List<SeedData.ErrandSeed> errands;

	private final UUID baseId = UUID.randomUUID();

	private final UUID mathSubjectId = UUID.randomUUID();

	@BeforeEach
	void setUp() {
		errandSource = mock(ErrandSource.class);
		productWrites = mock(ProductWrites.class);
		assignmentWrites = mock(AssignmentWrites.class);
		productStore = mock(ProductStore.class);
		personRepository = mock(PersonRepository.class);
		mapper = new PersonUserMapper(new ObjectMapper());
		errands = List.of(new SeedData.ErrandSeed("Review", "notes", "SIMPLE", "alice", "Carol", "Math", 3, null, null,
				List.of(new SeedData.TaskSeed("a", true), new SeedData.TaskSeed("b", false)), null, null));
		// The base row's id comes from the post_id_seq sequence (6.1 slice 17).
		when(productWrites.nextPostId()).thenReturn(baseId);
		seeder = new ErrandSeeder(errandSource, productWrites, assignmentWrites, productStore, personRepository, mapper,
				new ErrandTaskSeeding(productWrites, new ObjectMapper(), mock(TaskStateRecorder.class),
						personRepository, mapper),
				new ErrandHabitSeeding(mock(HabitStateRecorder.class)), new ErrandQuizSeeding(mock(ProductSource.class),
						mock(ProductWrites.class), new ObjectMapper(), mock(SubmitRecorder.class)));
	}

	@Test
	void createsSimpleErrandResolvingStaffSubjectAndTasks() {
		when(errandSource.all()).thenReturn(List.of());
		Person owner = new Person();
		owner.setId(1L);
		owner.setName("{\"login\":\"alice\"}");
		Person assignee = new Person();
		assignee.setId(2L);
		assignee.setName("{\"login\":\"Carol\"}");
		when(personRepository.findByLogin("alice")).thenReturn(Optional.of(owner));
		when(personRepository.findByLogin("Carol")).thenReturn(Optional.of(assignee));
		when(productStore.subjectIdByName("Math")).thenReturn(mathSubjectId);

		seeder.seed(errands);

		ArgumentCaptor<Errand> captor = ArgumentCaptor.forClass(Errand.class);
		verify(assignmentWrites).writeErrand(captor.capture());
		Errand saved = captor.getValue();
		assertEquals(baseId, saved.getId());
		assertEquals("Review", saved.getTitle());
		assertEquals(ErrandKind.SIMPLE, saved.getKind());
		assertEquals(Long.valueOf(1L), saved.getAuthorId());
		assertEquals(Long.valueOf(2L), saved.getAssigneeId());
		assertEquals(mathSubjectId, saved.getSubjectId());
		verify(productWrites, times(2)).writeTask(any(ErrandTask.class), any(Errand.class));
	}

	@Test
	void skipsWhenTitleAlreadyExists() {
		Errand existing = new Errand();
		existing.setTitle("Review");
		when(errandSource.all()).thenReturn(List.of(existing));
		seeder.seed(errands);
		verify(productWrites, never()).writePost(any(Post.class));
	}

	@Test
	void skipsWhenOwnerMissing() {
		when(errandSource.all()).thenReturn(List.of());
		// the owner lookup's default (no row) is the missing-owner surface
		seeder.seed(errands);
		verify(productWrites, never()).writePost(any(Post.class));
	}

}

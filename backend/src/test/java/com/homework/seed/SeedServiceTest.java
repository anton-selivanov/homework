package com.homework.seed;

import com.homework.dto.seed.SeedResult;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The runtime per-seeder seed/drop: a run seeds the package's sections in dependency
 * order inside one transaction (rollback + no stamp/audit on failure) and claims the rows
 * in specs; a drop delegates the FK-safe cascade to {@link SeedDrop} (see
 * {@code SeedDropTest}) and audits only when rows were actually removed.
 */
class SeedServiceTest {

	private TransactionTemplate transactionTemplate;

	private TransactionStatus status;

	private UserSeeder userSeeder;

	private SubjectSeeder subjectSeeder;

	private PostSeeder postSeeder;

	private BookSeeder bookSeeder;

	private MediaSeeder mediaSeeder;

	private OccasionSeeder occasionSeeder;

	private ErrandSeeder errandSeeder;

	private QuizPoolSeeder quizPoolSeeder;

	private CommentSeeder commentSeeder;

	private ReportSeeder reportSeeder;

	private SeedFlagStamper seedFlagStamper;

	private AuditService auditService;

	private SeedDrop seedDrop;

	private SeedService seedService;

	@BeforeEach
	void setUp() {
		transactionTemplate = mock(TransactionTemplate.class);
		status = mock(TransactionStatus.class);
		userSeeder = mock(UserSeeder.class);
		subjectSeeder = mock(SubjectSeeder.class);
		postSeeder = mock(PostSeeder.class);
		bookSeeder = mock(BookSeeder.class);
		mediaSeeder = mock(MediaSeeder.class);
		occasionSeeder = mock(OccasionSeeder.class);
		errandSeeder = mock(ErrandSeeder.class);
		quizPoolSeeder = mock(QuizPoolSeeder.class);
		commentSeeder = mock(CommentSeeder.class);
		reportSeeder = mock(ReportSeeder.class);
		seedFlagStamper = mock(SeedFlagStamper.class);
		auditService = mock(AuditService.class);
		seedDrop = mock(SeedDrop.class);
		// Invoke the transactional callback the service registers.
		doAnswer(inv -> {
			inv.<Consumer<TransactionStatus>>getArgument(0).accept(status);
			return null;
		}).when(transactionTemplate).executeWithoutResult(any());
		seedService = new SeedService(transactionTemplate, userSeeder, subjectSeeder, postSeeder, bookSeeder,
				mediaSeeder, occasionSeeder, errandSeeder, quizPoolSeeder, commentSeeder, reportSeeder, seedFlagStamper,
				auditService, seedDrop);
	}

	// ------------------------------------------------------------------
	// per-seeder surface (run a package / drop by id)
	// ------------------------------------------------------------------

	@Test
	void runPackageSeedsOnlyItsSectionsAndStampsWithItsId() {
		when(seedFlagStamper.stamp(any(SeedData.class), any(SeedFlagSpec.class))).thenReturn(4);
		SeedData data = new SeedData(
				List.of(new SeedData.UserSeed("parent1", "p@x.com", "EDITOR", true, "Parent 1", "pw")), null, null,
				null, null, null, null, null);
		SeedPackage seedPackage = new SeedPackage("demo-users", "Demo users", "d", data);

		SeedResult result = seedService.run(seedPackage, null);

		assertEquals("seed", result.operation());
		assertEquals(4, result.rows());
		verify(userSeeder).seedUsers(data.users());
		verify(seedFlagStamper).stamp(data, new SeedFlagSpec("package", "demo-users"));
		verify(auditService).log(eq(AuditAction.SEED_RUN), contains("demo-users"));
		// Only the users section is present, so no content seeder runs.
		verify(subjectSeeder, never()).seed(anyList());
		verify(postSeeder, never()).seed(anyList());
	}

	@Test
	void seededUsersIsThePresenceCountOfTheSeederAccounts() {
		SeedData data = new SeedData(List.of(new SeedData.UserSeed("alice", null, "EDITOR", false, null, null)), null,
				null, null, null, null, null, null);
		SeedPackage pkg = new SeedPackage("demo-users", "Demo users", "d", data);
		when(userSeeder.existingUsers(data.users())).thenReturn(1);

		assertEquals(1, seedService.seededUsers(pkg));
		verify(userSeeder).existingUsers(data.users());
	}

	@Test
	void seededRowsIsTheFlaggedContentCountOfTheSeeder() {
		when(seedDrop.count("example")).thenReturn(6L);

		assertEquals(6, seedService.seededRows("example"));
		verify(seedDrop).count("example");
	}

	@Test
	void dropPackageDelegatesToTheFilteredDrop() {
		when(seedDrop.drop("example")).thenReturn(6L);

		SeedResult result = seedService.drop("example");

		assertEquals("drop", result.operation());
		assertEquals(6, result.rows());
		verify(seedDrop).drop("example");
		verify(auditService).log(eq(AuditAction.SEED_DROP), contains("example"));
	}

}

package com.homework.seed;

import com.homework.carrier.Errand;
import java.util.UUID;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.ContentBase;
import com.homework.carrier.User;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.product.ProductStore;
import com.homework.seed.errand.ErrandHabitSeeding;
import com.homework.seed.errand.ErrandQuizSeeding;
import com.homework.seed.errand.ErrandTaskSeeding;
import com.homework.service.assignment.AssignmentWrites;
import com.homework.service.assignment.ErrandSource;
import com.homework.service.product.ProductWrites;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Seeds the sample errands (idempotent: an errand with an existing title is skipped,
 * along with its tasks / habit state / quiz payload). Runs after {@link UserSeeder} and
 * {@link SubjectSeeder} so owners, assignees and subjects already exist.
 *
 * <p>
 * Only creates what is missing. Date fields in the seeder's package are relative day
 * offsets from today so the sample data always looks current. The seed transaction is
 * owned by {@link SeedService#run(SeedPackage)}, so a failure rolls back every entity
 * created here.
 */
@Component
public class ErrandSeeder {

	private static final Logger log = LoggerFactory.getLogger(ErrandSeeder.class);

	/**
	 * The re-pointed read source (refactor plan 6.1, slice 14): the idempotency check
	 * runs on the errand surface (the legacy {@code errand} table is gone).
	 */
	private final ErrandSource errandSource;

	private final ProductWrites productWrites;

	/**
	 * The ticket write (refactor plan 6.1, slice 14): a seeded errand is its ticket —
	 * written at seed time, the same write path the errand service uses.
	 */
	private final AssignmentWrites assignmentWrites;

	private final ProductStore productStore;

	private final PersonRepository personRepository;

	private final PersonUserMapper mapper;

	private final ErrandTaskSeeding taskSeeding;

	private final ErrandHabitSeeding habitSeeding;

	private final ErrandQuizSeeding quizSeeding;

	public ErrandSeeder(ErrandSource errandSource, ProductWrites productWrites, AssignmentWrites assignmentWrites,
			ProductStore productStore, PersonRepository personRepository, PersonUserMapper mapper,
			ErrandTaskSeeding taskSeeding, ErrandHabitSeeding habitSeeding, ErrandQuizSeeding quizSeeding) {
		this.errandSource = errandSource;
		this.productWrites = productWrites;
		this.assignmentWrites = assignmentWrites;
		this.productStore = productStore;
		this.personRepository = personRepository;
		this.mapper = mapper;
		this.taskSeeding = taskSeeding;
		this.habitSeeding = habitSeeding;
		this.quizSeeding = quizSeeding;
	}

	/** Seeds the given errands (idempotent: an existing title is skipped). */
	public void seed(List<SeedData.ErrandSeed> errands) {
		if (errands == null || errands.isEmpty()) {
			return;
		}
		LocalDate today = LocalDate.now(ZoneOffset.UTC);
		// Idempotency on the errand surface (refactor plan 6.1, slice 14 — the legacy
		// errand table went with the table's drop): an errand whose title already exists
		// is skipped, so its seeded payload is never rewritten on later startups.
		Set<String> existingTitles = errandSource.all().stream().map(Errand::getTitle).collect(Collectors.toSet());
		int created = 0;
		for (SeedData.ErrandSeed seed : errands) {
			if (existingTitles.contains(seed.title())) {
				log.info("Errand '{}' already exists - skipping", seed.title());
				continue;
			}
			User owner = personRepository.findByLogin(seed.ownerUsername()).map(mapper::toUser).orElse(null);
			User assignee = personRepository.findByLogin(seed.assigneeUsername()).map(mapper::toUser).orElse(null);
			if (owner == null || assignee == null) {
				log.warn("Missing owner/assignee for errand '{}' - skipping", seed.title());
				continue;
			}
			// Product-primary (6.1 slice 16): the subject is a product row, resolved by
			// name.
			UUID subjectId = seed.subjectName() == null ? null : productStore.subjectIdByName(seed.subjectName());

			boolean recurring = Boolean.TRUE.equals(seed.recurring());
			// Product-primary (6.1 slice 17): the base row's id comes from the
			// post_id_seq sequence (the legacy base table went with the post drop).
			ContentBase base = new ContentBase();
			base.setId(productWrites.nextPostId());
			base.setTitle(seed.title());
			base.setContent(seed.description());
			base.setAuthorId(owner.getId());
			base.setSubjectId(subjectId);
			Instant now = Instant.now();
			base.setCreatedAt(now);
			base.setUpdatedAt(now);
			ContentBase savedBase = base;

			Errand errand = new Errand();
			errand.setId(savedBase.getId());
			errand.setTitle(seed.title());
			errand.setContent(seed.description());
			errand.setKind(ErrandKind.valueOf(seed.kind()));
			errand.setAuthorId(owner.getId());
			errand.setAssigneeId(assignee.getId());
			errand.setSubjectId(subjectId);
			errand.setDueAt(atDayStart(today, seed.dueDayOffset()));
			errand.setIsRecurring(recurring);
			errand.setRecurrenceRule(recurring ? seed.recurrenceRule() : null);
			errand.setCreatedAt(savedBase.getCreatedAt());
			errand.setUpdatedAt(savedBase.getUpdatedAt());

			productWrites.writePost(savedBase);
			taskSeeding.seed(errand, seed.tasks());
			habitSeeding.seed(errand.getId(), today, seed.habit());
			quizSeeding.seed(errand, today, subjectId, seed.quiz());
			// The ticket (the assignment) — after the kind payloads, so a QUIZ link is
			// already on the carrier when the ticket is stamped.
			assignmentWrites.writeErrand(errand);

			created++;
			log.info("Created errand '{}' (id={}, kind={}, owner={})", errand.getId(), errand.getTitle(), seed.kind(),
					owner.getUsername());
		}
		log.info("Errands seeded: {} created", created);
	}

	/**
	 * Local midnight (UTC) {@code dayOffset} days from {@code today}; {@code null} when
	 * absent.
	 */
	private Instant atDayStart(LocalDate today, Integer dayOffset) {
		if (dayOffset == null) {
			return null;
		}
		return today.plusDays(dayOffset).atStartOfDay(ZoneOffset.UTC).toInstant();
	}

}

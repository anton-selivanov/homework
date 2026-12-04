package com.homework.seed;

import com.homework.carrier.User;
import com.homework.dto.errand.ErrandHabitResponse;
import com.homework.dto.errand.ErrandQuizResponse;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.seed.SeedMembers;
import com.homework.dto.post.PostResponse;
import com.homework.dto.quiz.QuestionOption;
import com.homework.dto.quiz.QuestionResponse;
import com.homework.dto.quiz.QuizResponse;
import com.homework.dto.subject.SubjectResponse;
import com.homework.entity.Person;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.PersonRepository;
import com.homework.service.account.PersonUserMapper;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.errand.ErrandService;
import com.homework.service.occasion.OccasionService;
import com.homework.service.post.PostService;
import com.homework.service.product.ProductSource;
import com.homework.service.quiz.QuestionService;
import com.homework.service.quiz.QuizService;
import com.homework.service.subject.SubjectService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The admin's "bush" capture surface: build a seeder out of live entities. Toggling an
 * entity in captures it as a snapshot (its seed shape, references resolved to
 * <b>names</b>) plus its forward closure (the subjects / users / quiz it points at);
 * toggling it out removes the entity and prunes any forward-closure member no remaining
 * entity still references. Media is never captured; the captured seeder is a snapshot,
 * not a link.
 */
@Service
public class SeedCaptureService {

	private final PostService postService;

	private final SubjectService subjectService;

	private final OccasionService occasionService;

	private final QuizService quizService;

	private final QuestionService questionService;

	private final ErrandService errandService;

	private final ProductSource productSource;

	private final PersonRepository personRepository;

	private final PersonUserMapper personUserMapper;

	private final SeedPackagesStore seedPackagesStore;

	private final AuditService auditService;

	public SeedCaptureService(PostService postService, SubjectService subjectService, OccasionService occasionService,
			QuizService quizService, QuestionService questionService, ErrandService errandService,
			ProductSource productSource, PersonRepository personRepository, PersonUserMapper personUserMapper,
			SeedPackagesStore seedPackagesStore, AuditService auditService) {
		this.postService = postService;
		this.subjectService = subjectService;
		this.occasionService = occasionService;
		this.quizService = quizService;
		this.questionService = questionService;
		this.errandService = errandService;
		this.productSource = productSource;
		this.personRepository = personRepository;
		this.personUserMapper = personUserMapper;
		this.seedPackagesStore = seedPackagesStore;
		this.auditService = auditService;
	}

	/**
	 * Captures one live entity (plus its forward closure) into the named seeder, deduping
	 * by the entity's key. A repeat capture replaces the entry with the entity's current
	 * shape.
	 */
	// Read-write (not read-only): add captures + saves the seeder AND writes the audit
	// record — a JPA write that a read-only transaction would reject.
	@Transactional
	public SeedPackage add(String seederId, String kind, String idKey, String nameKey) {
		SeedPackage seedPackage = seedPackagesStore.get(seederId);
		SeedData merged = merge(seedPackage.data(), capture(kind, idKey));
		SeedPackage saved = seedPackagesStore.save(withData(seedPackage, merged));
		auditService.log(AuditAction.SEED_ADD,
				"Captured " + kind + " '" + nameKey + "' into seeder '" + seederId + "'");
		return saved;
	}

	/**
	 * Removes one captured entity from the named seeder (a no-op when it is absent) and
	 * prunes any subject / user / quiz no remaining entity still references.
	 */
	// Read-write (not read-only): remove prunes + saves the seeder AND writes the audit
	// record — a JPA write that a read-only transaction would reject.
	@Transactional
	public SeedPackage remove(String seederId, String kind, String key) {
		SeedPackage seedPackage = seedPackagesStore.get(seederId);
		SeedData pruned = prune(removed(seedPackage.data(), kind, key));
		SeedPackage saved = seedPackagesStore.save(withData(seedPackage, pruned));
		auditService.log(AuditAction.SEED_REMOVE, "Removed " + kind + " '" + key + "' from seeder '" + seederId + "'");
		return saved;
	}

	/**
	 * The seeder's captured members, keyed by each section's dedup key (the subject /
	 * post / occasion / errand / quiz title, the user login) — the membership set the
	 * detail-page toggle reads.
	 */
	@Transactional(readOnly = true)
	public SeedMembers members(String seederId) {
		SeedPackage seedPackage = seedPackagesStore.get(seederId);
		SeedData data = seedPackage.data() != null ? seedPackage.data() : SeedData.empty();
		return new SeedMembers(names(data.subjects(), SeedData.SubjectSeed::name),
				names(data.users(), SeedData.UserSeed::username), names(data.posts(), SeedData.PostSeed::title),
				names(data.occasions(), SeedData.OccasionSeed::title),
				names(data.errands(), SeedData.ErrandSeed::title), names(data.quizzes(), SeedData.QuizPoolSeed::title));
	}

	/** The per-kind captured entries (only the sections this entity touches are set). */
	private record Capture(List<SeedData.SubjectSeed> subjects, List<SeedData.UserSeed> users,
			List<SeedData.PostSeed> posts, List<SeedData.OccasionSeed> occasions, List<SeedData.ErrandSeed> errands,
			List<SeedData.QuizPoolSeed> quizzes) {

	}

	// ------------------------------------------------------------------
	// Per-kind capture (forward closure)
	// ------------------------------------------------------------------

	private Capture capture(String kind, String key) {
		switch (kind) {
			case "post":
				return capturePost(UUID.fromString(key));
			case "subject":
				return captureSubject(UUID.fromString(key));
			case "occasion":
				return captureOccasion(UUID.fromString(key));
			case "quiz":
				return captureQuiz(UUID.fromString(key));
			case "errand":
				return captureErrand(UUID.fromString(key));
			case "user":
				return captureUser(Long.parseLong(key));
			default:
				throw new IllegalArgumentException("Unknown capture kind: " + kind);
		}
	}

	private Capture capturePost(UUID id) {
		PostResponse post = postService.getPostById(id);
		List<SeedData.SubjectSeed> subjects = dropped(List.of(toSubjectSeed(post.subjectName())));
		List<SeedData.UserSeed> users = dropped(List.of(toUserSeedByUsername(post.authorName())));
		return new Capture(subjects, users,
				List.of(new SeedData.PostSeed(post.title(), post.content(), post.subjectName(), post.authorName())),
				null, null, null);
	}

	private Capture captureSubject(UUID id) {
		SubjectResponse subject = subjectService.getSubjectById(id);
		return new Capture(List.of(toSubjectSeed(subject)), null, null, null, null, null);
	}

	private Capture captureOccasion(UUID id) {
		OccasionResponse occasion = occasionService.getOccasionById(id);
		String subjectName = subjectNameOf(occasion.subjectId());
		SeedData.OccasionSeed seed = new SeedData.OccasionSeed(occasion.title(), subjectName,
				dayOffset(occasion.startAt()), durationDays(occasion.startAt(), occasion.endAt()), occasion.location());
		return new Capture(dropped(List.of(toSubjectSeed(subjectName))), null, null, List.of(seed), null, null);
	}

	private Capture captureQuiz(UUID id) {
		QuizResponse quiz = quizService.getQuiz(id);
		// A standalone pool carries no stored shuffle (the per-errand shuffle lives on
		// the
		// errand), so capture the seed default (shuffle on).
		SeedData.QuizPoolSeed seed = new SeedData.QuizPoolSeed(quiz.title(), true,
				toQuestionSeeds(questionService.listQuestions(id)));
		return new Capture(null, null, null, null, null, List.of(seed));
	}

	private Capture captureErrand(UUID id) {
		ErrandResponse errand = errandService.get(id);
		String owner = errand.ownerName();
		String assignee = errand.assigneeName();

		List<SeedData.UserSeed> users = new ArrayList<>();
		SeedData.UserSeed ownerSeed = toUserSeedByUsername(owner);
		if (ownerSeed != null) {
			users.add(ownerSeed);
		}
		if (assignee != null && !assignee.equals(owner)) {
			SeedData.UserSeed assigneeSeed = toUserSeedByUsername(assignee);
			if (assigneeSeed != null) {
				users.add(assigneeSeed);
			}
		}

		List<SeedData.TaskSeed> tasks = errand.tasks() == null ? null
				: errand.tasks()
					.stream()
					.map(task -> new SeedData.TaskSeed(task.text(), Boolean.TRUE.equals(task.done())))
					.collect(Collectors.toList());

		SeedData.ErrandSeed seed = new SeedData.ErrandSeed(errand.title(), errand.description(), errand.kind().name(),
				owner, assignee, errand.subjectName(), dayOffset(errand.dueAt()),
				Boolean.TRUE.equals(errand.isRecurring()), errand.recurrenceRule(), tasks, toHabitSeed(errand.habit()),
				toQuizSeed(errand.quiz()));

		return new Capture(dropped(List.of(toSubjectSeed(errand.subjectName()))), dropped(users), null, null,
				List.of(seed), null);
	}

	private Capture captureUser(Long id) {
		Person person = personRepository.findById(id)
			.orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
		User account = personUserMapper.toUser(person);
		return new Capture(null,
				List.of(new SeedData.UserSeed(account.getUsername(), account.getEmail(),
						account.getRole() != null ? account.getRole().name() : null, account.getParent(),
						account.getNickname(), null, account.getPassword())),
				null, null, null, null);
	}

	// ------------------------------------------------------------------
	// Seed-shape builders
	// ------------------------------------------------------------------

	private SeedData.SubjectSeed toSubjectSeed(SubjectResponse subject) {
		if (subject == null) {
			return null;
		}
		return new SeedData.SubjectSeed(subject.name(), subject.description(), subject.color(),
				subject.orderNumber() != null ? subject.orderNumber() : 0);
	}

	private SeedData.SubjectSeed toSubjectSeed(String name) {
		if (name == null || name.isBlank()) {
			return null;
		}
		return new SeedData.SubjectSeed(name, null, null, 0);
	}

	private SeedData.UserSeed toUserSeedByUsername(String username) {
		if (username == null || username.isBlank()) {
			return null;
		}
		Optional<Person> person = personRepository.findByLogin(username);
		if (person.isPresent()) {
			User account = personUserMapper.toUser(person.get());
			if (account != null) {
				return new SeedData.UserSeed(account.getUsername(), account.getEmail(),
						account.getRole() != null ? account.getRole().name() : null, account.getParent(),
						account.getNickname(), null, account.getPassword());
			}
		}
		return new SeedData.UserSeed(username, null, "READER", false, null, null, null);
	}

	private SeedData.HabitSeed toHabitSeed(ErrandHabitResponse habit) {
		if (habit == null) {
			return null;
		}
		int current = habit.currentStreak() != null ? habit.currentStreak() : 0;
		int longest = habit.longestStreak() != null ? habit.longestStreak() : 0;
		Integer lastOffset = habit.lastCompletedAt() == null ? null
				: (int) ChronoUnit.DAYS.between(LocalDate.now(ZoneOffset.UTC), habit.lastCompletedAt());
		return new SeedData.HabitSeed(current, longest, lastOffset);
	}

	private SeedData.QuizSeed toQuizSeed(ErrandQuizResponse quiz) {
		if (quiz == null) {
			return null;
		}
		List<SeedData.QuestionSeed> questions = quiz.quizId() == null ? List.of()
				: toQuestionSeeds(questionService.listQuestions(quiz.quizId()));
		SeedData.SubmissionSeed submission = null;
		if (quiz.lastSubmission() != null) {
			Instant submittedAt = quiz.lastSubmission().submittedAt();
			submission = new SeedData.SubmissionSeed(
					quiz.lastSubmission().score() != null ? quiz.lastSubmission().score() : 0.0,
					quiz.lastSubmission().totalCount() != null ? quiz.lastSubmission().totalCount() : 0,
					submittedAt == null ? null : (int) ChronoUnit.DAYS.between(LocalDate.now(ZoneOffset.UTC),
							submittedAt.atZone(ZoneOffset.UTC).toLocalDate()));
		}
		return new SeedData.QuizSeed(quiz.quizTitle(), quiz.shuffle(), questions, submission);
	}

	private List<SeedData.QuestionSeed> toQuestionSeeds(List<QuestionResponse> questions) {
		if (questions == null) {
			return List.of();
		}
		return questions.stream()
			.map(question -> new SeedData.QuestionSeed(question.prompt(), question.type().name(),
					toOptionSeeds(question.options()),
					question.scorerStrategy() != null ? question.scorerStrategy().name() : null))
			.collect(Collectors.toList());
	}

	private List<SeedData.QuestionOptionSeed> toOptionSeeds(List<QuestionOption> options) {
		if (options == null || options.isEmpty()) {
			return null;
		}
		return options.stream()
			.map(option -> new SeedData.QuestionOptionSeed(option.text(),
					option.score() != null ? option.score().doubleValue() : 0.0))
			.collect(Collectors.toList());
	}

	private String subjectNameOf(UUID subjectId) {
		if (subjectId == null) {
			return null;
		}
		try {
			com.homework.carrier.Subject subject = productSource.subjectById(subjectId);
			return subject != null ? subject.getName() : null;
		}
		catch (RuntimeException e) {
			return null; // a missing subject is a forward-ref the seeder will simply skip
		}
	}

	private int dayOffset(Instant instant) {
		if (instant == null) {
			return 0;
		}
		return (int) ChronoUnit.DAYS.between(LocalDate.now(ZoneOffset.UTC),
				instant.atZone(ZoneOffset.UTC).toLocalDate());
	}

	private int durationDays(Instant start, Instant end) {
		if (start == null || end == null) {
			return 1;
		}
		long days = ChronoUnit.DAYS.between(start.atZone(ZoneOffset.UTC).toLocalDate(),
				end.atZone(ZoneOffset.UTC).toLocalDate());
		return days < 0 ? 1 : (int) days + 1;
	}

	/** A list with its nulls removed (so an absent forward-ref adds nothing). */
	private <T> List<T> dropped(List<T> list) {
		return list.stream().filter(Objects::nonNull).collect(Collectors.toList());
	}

	// ------------------------------------------------------------------
	// Merge (add) + prune (remove)
	// ------------------------------------------------------------------

	private SeedData merge(SeedData base, Capture capture) {
		SeedData data = base != null ? base : SeedData.empty();
		return data.withUsers(mergeSection(data.users(), capture.users(), SeedData.UserSeed::username))
			.withSubjects(mergeSection(data.subjects(), capture.subjects(), SeedData.SubjectSeed::name))
			.withPosts(mergeSection(data.posts(), capture.posts(), SeedData.PostSeed::title))
			.withOccasions(mergeSection(data.occasions(), capture.occasions(), SeedData.OccasionSeed::title))
			.withErrands(mergeSection(data.errands(), capture.errands(), SeedData.ErrandSeed::title))
			.withQuizzes(mergeSection(data.quizzes(), capture.quizzes(), SeedData.QuizPoolSeed::title));
	}

	/**
	 * Removes the given key from the section the kind lives in (the others untouched).
	 */
	private SeedData removed(SeedData base, String kind, String key) {
		SeedData data = base != null ? base : SeedData.empty();
		return switch (kind) {
			case "subject" -> data.withSubjects(filterKey(data.subjects(), SeedData.SubjectSeed::name, key));
			case "user" -> data.withUsers(filterKey(data.users(), SeedData.UserSeed::username, key));
			case "post" -> data.withPosts(filterKey(data.posts(), SeedData.PostSeed::title, key));
			case "occasion" -> data.withOccasions(filterKey(data.occasions(), SeedData.OccasionSeed::title, key));
			case "errand" -> data.withErrands(filterKey(data.errands(), SeedData.ErrandSeed::title, key));
			case "quiz" -> data.withQuizzes(filterKey(data.quizzes(), SeedData.QuizPoolSeed::title, key));
			default -> throw new IllegalArgumentException("Unknown capture kind: " + kind);
		};
	}

	/**
	 * Drops every subject / user / quiz no remaining post / occasion / errand references
	 * (the forward closure that lost its last referrer).
	 */
	private SeedData prune(SeedData base) {
		SeedData data = base != null ? base : SeedData.empty();
		List<SeedData.PostSeed> posts = data.posts() != null ? data.posts() : List.of();
		List<SeedData.OccasionSeed> occasions = data.occasions() != null ? data.occasions() : List.of();
		List<SeedData.ErrandSeed> errands = data.errands() != null ? data.errands() : List.of();

		Set<String> referencedSubjects = new LinkedHashSet<>();
		Set<String> referencedUsers = new LinkedHashSet<>();
		Set<String> referencedQuizzes = new LinkedHashSet<>();
		for (SeedData.PostSeed post : posts) {
			addIfPresent(referencedSubjects, post.subjectName());
			addIfPresent(referencedUsers, post.authorUsername());
		}
		for (SeedData.OccasionSeed occasion : occasions) {
			addIfPresent(referencedSubjects, occasion.subjectName());
		}
		for (SeedData.ErrandSeed errand : errands) {
			addIfPresent(referencedSubjects, errand.subjectName());
			addIfPresent(referencedUsers, errand.ownerUsername());
			addIfPresent(referencedUsers, errand.assigneeUsername());
			if (errand.quiz() != null) {
				addIfPresent(referencedQuizzes, errand.quiz().quizTitle());
			}
		}

		// Only the forward-closure sections (users / subjects / quizzes) are pruned; the
		// content sections (posts / occasions / errands) and the rest pass through.
		return data.withUsers(keepReferenced(data.users(), SeedData.UserSeed::username, referencedUsers))
			.withSubjects(keepReferenced(data.subjects(), SeedData.SubjectSeed::name, referencedSubjects))
			.withQuizzes(keepReferenced(data.quizzes(), SeedData.QuizPoolSeed::title, referencedQuizzes));
	}

	private <T> List<T> mergeSection(List<T> existing, List<T> incoming, Function<T, String> keyFn) {
		if (incoming == null || incoming.isEmpty()) {
			return existing;
		}
		List<T> result = existing == null ? new ArrayList<>() : new ArrayList<>(existing);
		Set<String> seen = result.stream()
			.map(keyFn)
			.filter(Objects::nonNull)
			.collect(Collectors.toCollection(LinkedHashSet::new));
		for (T item : incoming) {
			String k = keyFn.apply(item);
			if (k != null && !seen.contains(k)) {
				result.add(item);
				seen.add(k);
			}
		}
		return result;
	}

	private <T> List<T> keepReferenced(List<T> section, Function<T, String> keyFn, Set<String> referenced) {
		if (section == null) {
			return null;
		}
		return section.stream().filter(item -> {
			String k = keyFn.apply(item);
			return k != null && referenced.contains(k);
		}).collect(Collectors.toList());
	}

	private <T> List<T> filterKey(List<T> section, Function<T, String> keyFn, String key) {
		if (section == null) {
			return null;
		}
		return section.stream().filter(item -> !key.equals(keyFn.apply(item))).collect(Collectors.toList());
	}

	private <T> List<String> names(List<T> section, Function<T, String> keyFn) {
		if (section == null) {
			return List.of();
		}
		return section.stream().map(keyFn).filter(Objects::nonNull).collect(Collectors.toList());
	}

	private static void addIfPresent(Set<String> set, String value) {
		if (value != null && !value.isBlank()) {
			set.add(value);
		}
	}

	private static SeedPackage withData(SeedPackage seedPackage, SeedData data) {
		return new SeedPackage(seedPackage.id(), seedPackage.name(), seedPackage.description(), data);
	}

}

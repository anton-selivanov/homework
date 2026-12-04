package com.homework.seed;

import java.util.List;

/**
 * Shape of one boot-seed file from the named folder under {@code classpath:seed/} (D25).
 * Each file is a <em>partial</em> dataset — any section may be absent — and holds data
 * only; the rules for how the data is applied live in the individual seeder classes.
 *
 * <p>
 * Each section may be absent (null) — a seeder (seed package) carries only the sections
 * it seeds. {@code users} (accounts) and {@code quizzes} (standalone question pools) are
 * the two sections added for the per-seeder surface (the admin's
 * {@code /api/seed/packages}).
 */
public record SeedData(List<UserSeed> users, List<SubjectSeed> subjects, List<PostSeed> posts,
		List<OccasionSeed> occasions, List<ErrandSeed> errands, BookSeed book, List<QuizPoolSeed> quizzes,
		List<CommentSeed> comments, List<MediaSeed> media) {

	/**
	 * Back-compat: the pre-media shape (a package that carries no media section).
	 */
	public SeedData(List<UserSeed> users, List<SubjectSeed> subjects, List<PostSeed> posts,
			List<OccasionSeed> occasions, List<ErrandSeed> errands, BookSeed book, List<QuizPoolSeed> quizzes,
			List<CommentSeed> comments) {
		this(users, subjects, posts, occasions, errands, book, quizzes, comments, null);
	}

	/**
	 * Back-compat constructor for the pre-users/quizzes/comments shape (the legacy
	 * catalog path).
	 */
	public SeedData(List<SubjectSeed> subjects, List<PostSeed> posts, List<OccasionSeed> occasions,
			List<ErrandSeed> errands, BookSeed book) {
		this(null, subjects, posts, occasions, errands, book, null, null, null);
	}

	/** A package with every section absent — the fresh "New seeder" shape. */
	public static SeedData empty() {
		return new SeedData(null, null, null, null, null, null, null, null, null);
	}

	// One-section-at-a-time replacement (an immutable copy with only the named section
	// changed, the others untouched) — so a partial edit never re-lists the whole shape:
	// `removed(...)` in the capture surface is one of these per kind instead of a
	// full-argument copy. A null argument clears the section.

	/** The same package with only the {@code users} section replaced. */
	public SeedData withUsers(List<UserSeed> users) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/** The same package with only the {@code subjects} section replaced. */
	public SeedData withSubjects(List<SubjectSeed> subjects) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/** The same package with only the {@code posts} section replaced. */
	public SeedData withPosts(List<PostSeed> posts) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/** The same package with only the {@code occasions} section replaced. */
	public SeedData withOccasions(List<OccasionSeed> occasions) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/** The same package with only the {@code errands} section replaced. */
	public SeedData withErrands(List<ErrandSeed> errands) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/** The same package with only the {@code book} section replaced. */
	public SeedData withBook(BookSeed book) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/** The same package with only the {@code quizzes} section replaced. */
	public SeedData withQuizzes(List<QuizPoolSeed> quizzes) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/** The same package with only the {@code comments} section replaced. */
	public SeedData withComments(List<CommentSeed> comments) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/** The same package with only the {@code media} section replaced. */
	public SeedData withMedia(List<MediaSeed> media) {
		return new SeedData(users, subjects, posts, occasions, errands, book, quizzes, comments, media);
	}

	/**
	 * An account the package creates (create-only; an existing account is never touched).
	 *
	 * <p>
	 * Credential: a hand-authored seeder carries a plaintext {@code password} (encoded on
	 * create); a seeder captured from a live account carries {@code passwordHash} (the
	 * account's bcrypt hash, stored verbatim — never re-encoded). When both are present
	 * the hash wins; when neither is, the create-only default ({@code "changeme"})
	 * applies.
	 */
	public record UserSeed(String username, String email, String role, Boolean parent, String nickname, String password,
			String passwordHash) {

		/** Back-compat: a hand-authored seeder with a plaintext password and no hash. */
		public UserSeed(String username, String email, String role, Boolean parent, String nickname, String password) {
			this(username, email, role, parent, nickname, password, null);
		}
	}

	/**
	 * A standalone quiz (question pool) the package creates (find-or-create by title).
	 */
	public record QuizPoolSeed(String title, Boolean shuffle, List<QuestionSeed> questions) {
	}

	/** A study subject. */
	public record SubjectSeed(String name, String description, String color, int orderNumber) {
	}

	/** A sample post, authored by an already-seeded user. */
	public record PostSeed(String title, String content, String subjectName, String authorUsername) {
	}

	/**
	 * A comment on a parent entity — a plain post whose body <em>starts</em> with a
	 * {@code [Re](...)} link to its target (see {@code ReGrammar}). {@code parentTitle}
	 * is the title of the post being commented on (a content post, or another seeded
	 * comment for a nested reply). Authored by an already-seeded user.
	 */
	public record CommentSeed(String title, String parentTitle, String authorUsername, String body) {
	}

	/**
	 * A hand-written <em>proof</em> post: the evidence a student attaches to a task or a
	 * habit completion (a plain post, authored by the doer). Linked to the task's /
	 * habit's state by the seeders that carry it ({@link TaskSeed} / {@link HabitSeed}).
	 */
	public record ProofSeed(String title, String authorUsername, String body) {
	}

	/**
	 * A media file the package carries <b>as a real file</b> next to its
	 * {@code package.json} (a packaged seeder is a directory: {@code <id>/package.json} +
	 * {@code <id>/media/...}). On a run, {@code file} (its path <em>relative to the
	 * package directory</em>, e.g. {@code media/screenshot.png}) is read from disk and
	 * stored as a {@code media} row, the post whose body references
	 * {@code @media:<token>@} has that placeholder resolved to the stored URL, and the
	 * file is linked into that post's {@code references->media} (so the file is owned by
	 * the post — a seeder drop removes it for free, and the media self-heal rules A/B/C
	 * keep it consistent). {@code alt} is the alt text.
	 */
	public record MediaSeed(String token, String file, String alt) {
	}

	/** A sample calendar occasion, dated relative to today. */
	public record OccasionSeed(String title, String subjectName, int dayOffset, int durationDays, String location) {
	}

	/**
	 * A sample errand. Date fields are relative day offsets (positive = future) and may
	 * be {@code null} to omit the date. Only the fields that apply to the errand's
	 * {@code kind} are populated: SIMPLE has {@code tasks}, HABIT has {@code habit}, QUIZ
	 * has {@code quiz}.
	 */
	public record ErrandSeed(String title, String description, String kind, String ownerUsername,
			String assigneeUsername, String subjectName, Integer dueDayOffset, Boolean recurring, String recurrenceRule,
			List<TaskSeed> tasks, HabitSeed habit, QuizSeed quiz, Boolean report) {

		/** Back-compat: an errand with no explicit autoreport flag. */
		public ErrandSeed(String title, String description, String kind, String ownerUsername, String assigneeUsername,
				String subjectName, Integer dueDayOffset, Boolean recurring, String recurrenceRule,
				List<TaskSeed> tasks, HabitSeed habit, QuizSeed quiz) {
			this(title, description, kind, ownerUsername, assigneeUsername, subjectName, dueDayOffset, recurring,
					recurrenceRule, tasks, habit, quiz, null);
		}
	}

	/**
	 * A checklist item for a SIMPLE errand. {@code proof} (optional) is the hand-written
	 * evidence post this task is completed with.
	 */
	public record TaskSeed(String text, boolean done, ProofSeed proof) {

		/** Back-compat: a task with no proof. */
		public TaskSeed(String text, boolean done) {
			this(text, done, null);
		}
	}

	/**
	 * Streak state for a HABIT errand. {@code proof} (optional) is the hand-written
	 * evidence post backing the completion.
	 */
	public record HabitSeed(int currentStreak, int longestStreak, Integer lastCompletedDayOffset, ProofSeed proof) {

		/** Back-compat: a habit with no proof. */
		public HabitSeed(int currentStreak, int longestStreak, Integer lastCompletedDayOffset) {
			this(currentStreak, longestStreak, lastCompletedDayOffset, null);
		}
	}

	/**
	 * Quiz payload for a QUIZ errand: the quiz (question bank) plus an optional scored
	 * submission.
	 */
	public record QuizSeed(String quizTitle, Boolean shuffle, List<QuestionSeed> questions, SubmissionSeed submission) {
	}

	/**
	 * A question in the pool. {@code options} are the scored items;
	 * {@code scorerStrategy} how they combine.
	 */
	public record QuestionSeed(String prompt, String type, List<QuestionOptionSeed> options, String scorerStrategy) {
	}

	/** One scored option/keyword: a label plus its 0.0–1.0 weight. */
	public record QuestionOptionSeed(String text, double score) {
	}

	/** A pre-scored submission (the score is stored verbatim; no re-scoring on seed). */
	public record SubmissionSeed(double score, int totalCount, Integer submittedDayOffset) {
	}

	/**
	 * A linked "book": a subject, an author, and the ordered pages that make it up. The
	 * page bodies may carry {@code @TOKEN@} placeholders (see {@link BookPage}); the
	 * {@link BookSeeder} resolves them to {@code /posts/<id>} smart links once every page
	 * exists. May be absent (null) — the book is optional seed data.
	 */
	public record BookSeed(SubjectSeed subject, String authorUsername, List<BookPage> pages) {
	}

	/**
	 * One page of the book. {@code token} is its stable handle (e.g. {@code COVER}) and
	 * is used both to build a page's links and to reference that page from another page's
	 * body as an {@code @TOKEN@} placeholder.
	 */
	public record BookPage(String token, String title, String body) {
	}
}

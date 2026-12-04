package com.homework.seed;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Claims a seeder's rows: stamps {@code specs.seed} (a {@link SeedFlagSpec}) on the
 * {@code product} rows of its content — post base rows (plain posts, occasions, errands),
 * subjects, quizzes and questions — and on the {@code assignment} rows of its errands, so
 * the admin drop can find and remove that seeder's content by the flag.
 *
 * <p>
 * Matching is on the same keys the seeders use for their idempotency (title / name), so
 * exactly the rows a seeder would create <i>or</i> skip are covered. A run CLAIMS its
 * content: the matching rows are (re-)flagged with this seeder's origin/file even when
 * they already carry an older flag, so the seeder's drop and its "seeded" state see
 * exactly its rows.
 */
@Component
public class SeedFlagStamper {

	private static final Logger log = LoggerFactory.getLogger(SeedFlagStamper.class);

	private final JdbcTemplate jdbcTemplate;

	private final ObjectMapper objectMapper;

	public SeedFlagStamper(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
		this.jdbcTemplate = jdbcTemplate;
		this.objectMapper = objectMapper;
	}

	/**
	 * Stamps the given dataset with the given provenance flag — the per-seeder surface
	 * (the admin runs / drops one seeder at a time). A run CLAIMS its content: the
	 * matching rows are (re-)flagged with this seeder's origin/file even when they
	 * already carry an older flag (e.g. the boot seed's file name), so the seeder's drop
	 * and its "seeded" state see exactly its rows. Returns the number of rows claimed.
	 */
	public int stamp(SeedData data, SeedFlagSpec flag) {
		String flagJson = flagJson(flag);
		int n = stampProduct(data, flagJson);
		n += stampAssignments(data, flagJson);
		return n;
	}

	/**
	 * The product rows of one seed file (posts, book pages, occasions, errand base rows,
	 * subjects, quiz, questions).
	 */
	private int stampProduct(SeedData data, String flag) {
		int n = stampPostRows(postTitles(data.posts()), flag);
		if (data.book() != null) {
			n += stampPostRows(pageTitles(data.book()), flag);
			if (data.book().subject() != null && data.book().subject().name() != null) {
				n += stampSubjectRows(List.of(data.book().subject().name()), flag);
			}
		}
		n += stampPostRows(occasionTitles(data.occasions()), flag);
		// The mechanic posts (comments + task/habit proofs) are plain posts the seeder
		// created, so flag them by title like the other content for a clean drop.
		n += stampPostRows(commentTitles(data.comments()), flag);
		n += stampPostRows(proofTitles(data.errands()), flag);
		for (SeedData.ErrandSeed errand : list(data.errands())) {
			if (errand.title() != null) {
				// The errand's base row is a post row (errand.id = post.id).
				n += stampPostRows(List.of(errand.title()), flag);
			}
			if (errand.quiz() != null && errand.quiz().quizTitle() != null) {
				String quizTitle = errand.quiz().quizTitle();
				n += stampQuizRows(List.of(quizTitle), flag);
				n += stampQuestionRows(List.of(quizTitle), flag);
			}
		}
		for (SeedData.QuizPoolSeed quiz : list(data.quizzes())) {
			if (quiz.title() != null) {
				n += stampQuizRows(List.of(quiz.title()), flag);
				n += stampQuestionRows(List.of(quiz.title()), flag);
			}
		}
		n += stampSubjectRows(subjectNames(data.subjects()), flag);
		return n;
	}

	/**
	 * The assignment rows of the errands in one seed file (0 when the file seeds no
	 * errands). Product-primary (6.1 slice 17 — the legacy {@code errand} + {@code post}
	 * tables are gone): the ticket is matched through the {@code ["post"]} base product
	 * whose name is the errand title (the seeders' idempotency key — one errand per
	 * title, so the ticket is unambiguous).
	 */
	private int stampAssignments(SeedData data, String flag) {
		List<String> errandTitles = new ArrayList<>();
		for (SeedData.ErrandSeed errand : list(data.errands())) {
			if (errand.title() != null) {
				errandTitles.add(errand.title());
			}
		}
		if (errandTitles.isEmpty()) {
			return 0;
		}
		return jdbcTemplate
			.update("UPDATE assignment a SET specs = jsonb_set(COALESCE(a.specs, '{}'::jsonb), '{seed}', ?::jsonb)"
					+ " WHERE EXISTS (SELECT 1 FROM product b WHERE b.kinds @> '[\"post\"]'::jsonb" + " AND b.name IN ("
					+ placeholders(errandTitles.size()) + ")" + " AND a.references #>> '{base,0}' = b.id::text)",
					argArray(flag, errandTitles));
	}

	private String flagJson(SeedFlagSpec flag) {
		return Json.serialize(objectMapper, flag);
	}

	private static String placeholders(int count) {
		return String.join(",", Collections.nCopies(count, "?"));
	}

	/**
	 * The flat bind arguments for a stamp: the flag document first, then one value per
	 * placeholder — passed as a single array, because a bare {@code String[]} would bind
	 * as one PG array parameter (the driver cannot cast it to {@code IN (...) } values).
	 */
	private static Object[] argArray(String flag, List<String> values) {
		Object[] args = new Object[values.size() + 1];
		args[0] = flag;
		for (int i = 0; i < values.size(); i++) {
			args[i + 1] = values.get(i);
		}
		return args;
	}

	/**
	 * The content base rows (any of: plain post, occasion, book page, errand base) whose
	 * titles are in the list. Product-primary (6.1 slice 17 — the legacy {@code post}
	 * base table is gone): the match is straight on the product rows — the {@code name}
	 * is the seeder's idempotency key, and the kind is one of the two base kinds
	 * ({@code ["post"]} for plain posts / pages / errand bases, {@code ["occasion"]} for
	 * the occasion rows the write path owns).
	 */
	private int stampPostRows(List<String> names, String flag) {
		return stampProductNames(names, "(p.kinds @> '[\"post\"]'::jsonb OR p.kinds @> '[\"occasion\"]'::jsonb)", flag);
	}

	/**
	 * The subject rows whose names are in the list. Product-primary (6.1 slice 16 — the
	 * legacy {@code subject} table is gone): the match is straight on the
	 * {@code ["subject"]} product rows by name (the seeder's idempotency key).
	 */
	private int stampSubjectRows(List<String> names, String flag) {
		return stampProductNames(names, "p.kinds @> '[\"subject\"]'::jsonb", flag);
	}

	/**
	 * The quiz rows whose titles are in the list. The quiz bank is product-primary now
	 * (refactor plan step 6.1, slice 15 — the legacy quiz table is gone), so the match is
	 * straight on the product rows: the ["quiz"] kind + the name (the seeders'
	 * idempotency key).
	 */
	private int stampQuizRows(List<String> titles, String flag) {
		return stampProductNames(titles, "p.kinds @> '[\"quiz\"]'::jsonb", flag);
	}

	/**
	 * The shared product-row stamp: every row whose kind matches the given predicate and
	 * whose name is in the list. Defining the SQL once keeps the base-row / subject /
	 * quiz stamps from drifting apart.
	 */
	private int stampProductNames(List<String> names, String kindPredicate, String flag) {
		if (names.isEmpty()) {
			return 0;
		}
		return jdbcTemplate.update(
				"UPDATE product p SET specs = jsonb_set(COALESCE(p.specs, '{}'::jsonb), '{seed}', ?::jsonb)" + " WHERE "
						+ kindPredicate + " AND p.name IN (" + placeholders(names.size()) + ")",
				argArray(flag, names));
	}

	/**
	 * The question rows that belong to a quiz with one of the titles. Product-primary now
	 * (refactor plan step 6.1, slice 15): the question products that are a member (their
	 * id in the quiz's references.members) of one of the titled quiz products.
	 */
	private int stampQuestionRows(List<String> quizTitles, String flag) {
		if (quizTitles.isEmpty()) {
			return 0;
		}
		return jdbcTemplate
			.update("UPDATE product p SET specs = jsonb_set(COALESCE(p.specs, '{}'::jsonb), '{seed}', ?::jsonb)"
					+ " WHERE p.kinds @> '[\"question\"]'::jsonb"
					+ " AND EXISTS (SELECT 1 FROM product z WHERE z.kinds @> '[\"quiz\"]'::jsonb" + " AND z.name IN ("
					+ placeholders(quizTitles.size()) + ")"
					+ " AND EXISTS (SELECT 1 FROM jsonb_array_elements(z.\"references\" -> 'members') AS member"
					+ " WHERE member ->> 'id' = p.id::text))", argArray(flag, quizTitles));
	}

	private static <T> List<T> list(List<T> list) {
		return list == null ? List.of() : list;
	}

	private static List<String> postTitles(List<SeedData.PostSeed> posts) {
		List<String> out = new ArrayList<>();
		for (SeedData.PostSeed post : list(posts)) {
			if (post.title() != null) {
				out.add(post.title());
			}
		}
		return out;
	}

	private static List<String> occasionTitles(List<SeedData.OccasionSeed> occasions) {
		List<String> out = new ArrayList<>();
		for (SeedData.OccasionSeed occasion : list(occasions)) {
			if (occasion.title() != null) {
				out.add(occasion.title());
			}
		}
		return out;
	}

	private static List<String> subjectNames(List<SeedData.SubjectSeed> subjects) {
		List<String> out = new ArrayList<>();
		for (SeedData.SubjectSeed subject : list(subjects)) {
			if (subject.name() != null) {
				out.add(subject.name());
			}
		}
		return out;
	}

	private static List<String> commentTitles(List<SeedData.CommentSeed> comments) {
		List<String> out = new ArrayList<>();
		for (SeedData.CommentSeed comment : list(comments)) {
			if (comment.title() != null) {
				out.add(comment.title());
			}
		}
		return out;
	}

	private static List<String> proofTitles(List<SeedData.ErrandSeed> errands) {
		List<String> out = new ArrayList<>();
		for (SeedData.ErrandSeed errand : list(errands)) {
			for (SeedData.TaskSeed task : list(errand.tasks())) {
				if (task.proof() != null && task.proof().title() != null) {
					out.add(task.proof().title());
				}
			}
			if (errand.habit() != null && errand.habit().proof() != null && errand.habit().proof().title() != null) {
				out.add(errand.habit().proof().title());
			}
		}
		return out;
	}

	private static List<String> pageTitles(SeedData.BookSeed book) {
		List<String> out = new ArrayList<>();
		for (SeedData.BookPage page : list(book.pages())) {
			if (page.title() != null) {
				out.add(page.title());
			}
		}
		return out;
	}

}

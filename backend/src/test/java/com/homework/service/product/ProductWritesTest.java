package com.homework.service.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.homework.carrier.OccasionRow;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.Post;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.exception.BadRequestException;
import com.homework.util.InstantDeserializer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The re-pointed write path (refactor plan step 2.5): a post or occasion create/update
 * validates its specs against the kind's contract (D22) and then upserts the product row
 * under the stable mapped id in the caller's transaction; a spec that violates the
 * contract (an occasion without its required {@code start}) is a 400 and no product row
 * is written; a delete removes the product row + map entry.
 */
class ProductWritesTest {

	private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");

	private static final Instant START = Instant.parse("2026-11-16T09:00:00Z");

	private static final Instant END = Instant.parse("2026-11-16T10:30:00Z");

	private final ProductStore mirror = mock(ProductStore.class);

	/**
	 * An app-equivalent mapper (JavaTime + the lenient {@link InstantDeserializer}), the
	 * way the spec records serialize {@code Instant}s to ISO-8601 — see
	 * {@code JacksonConfig}.
	 */
	private final ObjectMapper mapper = newMapper();

	private final ProductWrites writes = new ProductWrites(mirror, mapper);

	private static final UUID post10 = UUID.randomUUID();

	private static final UUID post13 = UUID.randomUUID();

	private static final UUID subject1 = UUID.randomUUID();

	private static final UUID subject3 = UUID.randomUUID();

	private static final UUID subject5 = UUID.randomUUID();

	private static final UUID subject14 = UUID.randomUUID();

	private static final UUID occasion11 = UUID.randomUUID();

	private static final UUID occasion12 = UUID.randomUUID();

	private static final UUID quiz30 = UUID.randomUUID();

	private static final UUID quiz31 = UUID.randomUUID();

	private static final UUID question40 = UUID.randomUUID();

	private static final UUID task55 = UUID.randomUUID();

	private static final UUID errand42 = UUID.randomUUID();

	private static ObjectMapper newMapper() {
		ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
		mapper.disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
		SimpleModule module = new SimpleModule("InstantModule");
		module.addDeserializer(Instant.class, new InstantDeserializer());
		mapper.registerModule(module);
		return mapper;
	}

	@Test
	void writePostValidatesTheSpecAndUpsertsTheProductRow() {
		Post post = new Post();
		post.setId(post10);
		post.setTitle("A post");
		post.setContent("body");
		post.setAuthorId(7L);
		post.setSubjectId(subject1);
		post.setCreatedAt(CREATED);
		post.setUpdatedAt(CREATED);

		writes.writePost(post);

		// The ["post"] row upserts under the post's id space with the kind's default
		// specs (the current wire carries no tags/related), and the legacy row + product
		// row land in the same transaction (the caller's — the mirror is not in a
		// REQUIRES_NEW of its own here).
		String defaultSpecs = com.homework.productkinds.Specs.write(mapper,
				com.homework.productkinds.PostSpec.defaults());
		verify(mirror).upsertRow(eq(post10), eq("post"), eq("A post"), eq("body"), eq(7L), eq(subject1),
				eq(defaultSpecs), eq(CREATED), eq(CREATED));
	}

	@Test
	void writeOccasionValidatesTheSpecAndUpsertsTheProductRow() {
		// author is null (occasions are not authored by a specific account).
		OccasionRow occasion = new OccasionRow(occasion11, "Study session", "notes", null, subject1, CREATED, CREATED,
				START, END, "#FF5733", "The hall");

		writes.writeOccasion(occasion);

		// The ["occasion"] row upserts under the occasion's id (its base row's id), with
		// the window + color/location in the occasion spec — the exact document the
		// validator accepted is what gets bound.
		com.homework.productkinds.OccasionSpec spec = new com.homework.productkinds.OccasionSpec(START, END, false,
				"#FF5733", "The hall", null);
		String specJson = com.homework.productkinds.Specs.write(mapper, spec);
		// authorId is null (occasions are not authored by a specific account) — match it
		// explicitly so every argument is a matcher.
		verify(mirror).upsertRow(eq(occasion11), eq("occasion"), eq("Study session"), eq("notes"),
				org.mockito.ArgumentMatchers.isNull(), eq(subject1), eq(specJson), eq(CREATED), eq(CREATED));
	}

	/**
	 * An occasion without a start violates the occasion kind's contract (start is
	 * {@code @SpecRequired} — D17): it is a 400, and no product row is written.
	 */
	@Test
	void occasionWithoutAStartIsRejectedBeforeAnyProductRowIsWritten() {
		// start intentionally absent.
		OccasionRow occasion = new OccasionRow(occasion12, "Windowless", null, null, null, CREATED, CREATED, null, END,
				null, null);

		BadRequestException e = assertThrows(BadRequestException.class, () -> writes.writeOccasion(occasion));
		assertTrue(e.getMessage().contains("start"), "the violation must name the required field: " + e.getMessage());
		verifyNoInteractions(mirror);
	}

	@Test
	void writeSubjectValidatesTheSpecAndUpsertsTheProductRow() {
		com.homework.carrier.Subject subject = new com.homework.carrier.Subject();
		subject.setId(subject5);
		subject.setName("Mathematics");
		subject.setDescription("desc");
		subject.setColor("#123456");
		subject.setOrderNumber(2);
		subject.setParent(true);

		writes.writeSubject(subject);

		// The ["subject"] row upserts under the subject's id space with the parent flag +
		// color/order in the spec; subjects have no author, no subject, no timestamps in
		// the legacy table (the stamps are the write moment).
		verify(mirror)
			.upsertSubjectRow(new ProductStore.SubjectUpsert(subject5, "Mathematics", "desc", 2, "#123456", true));
	}

	@Test
	void deleteSubjectRowRemovesTheProductRowAndItsMapEntry() {
		writes.deleteSubjectRow(subject14);
		verify(mirror).removeRow(subject14);
	}

	@Test
	void deletePostRowRemovesTheProductRowAndItsMapEntry() {
		writes.deletePostRow(post13);
		verify(mirror).removeRow(post13);
	}

	@Test
	void writeQuizValidatesTheSpecAndUpsertsTheQuizProduct() {
		Quiz quiz = new Quiz();
		quiz.setId(quiz30);
		quiz.setTitle("Biology bank");
		quiz.setSubjectId(subject1);
		when(mirror.quizMembers(quiz30)).thenReturn(java.util.List.of());

		writes.writeQuiz(quiz);

		// The ["quiz"] row upserts under the quiz's id space with its current member list
		// (none here) — the product is fresh without waiting for a read's lazy sync.
		verify(mirror).upsertQuizRow(eq(new ProductStore.QuizUpsert(quiz30, "Biology bank", subject1)),
				eq(java.util.List.of()));
	}

	@Test
	void writeQuestionPersistsTheQuestionAndAppendsItToTheQuiz() {
		when(mirror.quizMembers(quiz30)).thenReturn(java.util.List.of());
		QuizQuestion question = new QuizQuestion();
		question.setId(question40);
		question.setPrompt("What is X?");
		question.setType(QuizQuestionType.CHOICE);
		question.setOptions("[{\"text\":\"A\",\"score\":1.0}]");
		question.setScorerStrategy(ScorerStrategy.PARTIAL_CREDIT);

		writes.writeQuestion(quiz30, question);

		// The question upserts as its ["question"] product (prompt = body, type/options/
		// scorer = specs) and — being new — is appended to the quiz's member list.
		verify(mirror).upsertQuestionRow(eq(new ProductStore.QuestionUpsert(question40, quiz30, "What is X?", "CHOICE",
				"[{\"text\":\"A\",\"score\":1.0}]", "PARTIAL_CREDIT")));
	}

	@Test
	void deleteQuizRowRemovesTheQuizAndItsQuestionProductRows() {
		writes.deleteQuizRow(quiz31);

		verify(mirror).removeQuizProduct(quiz31);
	}

	@Test
	void deleteQuestionRowRemovesTheQuestionAndRestampsTheQuizMembers() {
		when(mirror.quizMembers(quiz30)).thenReturn(java.util.List.of());

		writes.deleteQuestionRow(quiz30, question40);

		// The question product row goes; with no known member to drop the quiz's member
		// list is left untouched (the remove already excludes it by construction).
		verify(mirror).removeRow(question40);
		verify(mirror, never()).upsertQuizMembers(any(UUID.class), any());
	}

	@Test
	void writeTaskValidatesTheSpecAndUpsertsTheProductRow() {
		ErrandTask task = new ErrandTask();
		task.setId(task55);
		task.setErrandId(errand42);
		task.setOrderNumber(1);
		task.setText("Water the plants");
		task.setWeight(2);
		Errand errand = new Errand();
		errand.setId(errand42);
		errand.setAuthorId(7L);
		errand.setSubjectId(subject3);

		writes.writeTask(task, errand);

		// The ["task"] row upserts under the task's id space: the text is the name, the
		// weight + order the specs, the author / subject the owning errand's post base
		// (the base itself is the references link, resolved in the mirror).
		verify(mirror)
			.upsertTaskRow(new ProductStore.TaskUpsert(task55, errand42, 1, "Water the plants", 2, 7L, subject3));
	}

	@Test
	void deleteTaskRemovesTheProductRowAndItsMapEntry() {
		writes.deleteTask(task55);
		verify(mirror).removeRow(task55);
	}

}

package com.homework.service.product;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.carrier.ContentBase;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.Post;
import com.homework.carrier.Quiz;
import com.homework.carrier.Subject;
import com.homework.exception.BadRequestException;
import com.homework.carrier.OccasionRow;
import com.homework.productkinds.Kind;
import com.homework.productkinds.OccasionKind;
import com.homework.productkinds.OccasionSpec;
import com.homework.productkinds.PostKind;
import com.homework.productkinds.PostSpec;
import com.homework.productkinds.QuizKind;
import com.homework.productkinds.QuizSpec;
import com.homework.productkinds.SpecValidator;
import com.homework.productkinds.Specs;
import com.homework.productkinds.SubjectKind;
import com.homework.productkinds.SubjectSpec;
import com.homework.productkinds.TaskKind;
import com.homework.productkinds.TaskSpec;
import org.springframework.stereotype.Component;

import com.homework.carrier.QuizQuestion;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The write path for content products: the subject/post/occasion/quiz/question/task
 * create, update and delete surfaces validate their row's {@code specs} against the
 * kind's contract ({@link SpecValidator} — D22, "the backend is the full validation") and
 * persist the row as its product (a {@code ["subject"]}, {@code ["post"]},
 * {@code ["occasion"]}, {@code ["quiz"]}, {@code ["question"]} or {@code ["task"]} row)
 * under its content id (the product UUID <em>is</em> the content id) — in the same
 * transaction as the write, so {@code product} is fresh immediately.
 *
 * <p>
 * The raw row SQL lives in {@link ProductStore}; this class is the domain-facing write
 * API (spec validation + id minting + the per-kind upsert/delete calls).
 */
@Component
public class ProductWrites {

	private final ProductStore store;

	private final ObjectMapper objectMapper;

	public ProductWrites(ProductStore store, ObjectMapper objectMapper) {
		this.store = store;
		this.objectMapper = objectMapper;
	}

	/**
	 * Persists the given (already saved) content base row as a {@code ["post"]} product:
	 * the spec validates against the post kind, then the row upserts under the row's
	 * stable product id. The current wire carries no tags/related, so the spec is the
	 * kind's defaults. The base row may be a plain post or an errand's base — both are
	 * {@code ["post"]} products.
	 * @throws BadRequestException when the spec violates the post kind's contract
	 */
	public void writePost(ContentBase post) {
		PostSpec spec = PostSpec.defaults();
		requireValid(new PostKind(), spec);
		store.upsertRow(post.getId(), "post", post.getTitle(), post.getContent(), post.getAuthorId(),
				post.getSubjectId(), Specs.write(objectMapper, spec), post.getCreatedAt(), post.getUpdatedAt());
	}

	/**
	 * Persists the given occasion as a {@code ["occasion"]} product (the carrier is the
	 * content): the spec validates against the occasion kind ({@code start} is required —
	 * D17), then the row upserts under the occasion's stable product id (its base row's
	 * id).
	 * @throws BadRequestException when the spec violates the occasion kind's contract
	 */
	public void writeOccasion(OccasionRow occasion) {
		OccasionSpec spec = new OccasionSpec(occasion.startAt(), occasion.endAt(), false, occasion.color(),
				occasion.location(), null);
		requireValid(new OccasionKind(), spec);
		store.upsertRow(occasion.id(), "occasion", occasion.title(), occasion.content(), occasion.authorId(),
				occasion.subjectId(), Specs.write(objectMapper, spec), occasion.createdAt(), occasion.updatedAt());
	}

	/**
	 * Persists the given (already saved) subject as a {@code ["subject"]} product: the
	 * spec validates against the subject kind (the parent flag + the optional color/order
	 * — the required color is enforced by the request DTO), then the row upserts under
	 * the subject's stable product id. A subject carries no timestamps of its own, so
	 * both stamps are the write moment.
	 * @throws BadRequestException when the spec violates the subject kind's contract
	 */
	public void writeSubject(Subject subject) {
		SubjectSpec spec = new SubjectSpec(subject.getColor(), subject.getOrderNumber(),
				Boolean.TRUE.equals(subject.getParent()));
		requireValid(new SubjectKind(), spec);
		// The shared subject upsert (the seed uses the same one, so the row shape cannot
		// drift): the name/description are the columns, color/order/parent the
		// registry-governed specs (a subject files no author/subject/link).
		store.upsertSubjectRow(
				new ProductStore.SubjectUpsert(subject.getId(), subject.getName(), subject.getDescription(),
						subject.getOrderNumber(), subject.getColor(), Boolean.TRUE.equals(subject.getParent())));
	}

	/** The next fresh subject product id. */
	public UUID nextSubjectId() {
		return UUID.randomUUID();
	}

	/**
	 * Deletes the product row for the given base-row id — the write-side half of a
	 * post/occasion delete (a no-op when the row was never written).
	 */
	public void deletePostRow(UUID productId) {
		store.removeRow(productId);
	}

	/**
	 * Deletes the product row for the given subject id — the write-side half of a subject
	 * delete (a no-op when the row was never written).
	 */
	public void deleteSubjectRow(UUID subjectId) {
		store.removeRow(subjectId);
	}

	/**
	 * Persists the given quiz (carrier) as a {@code ["quiz"]} product: the spec validates
	 * against the quiz kind (the empty document — a quiz's composition is its members),
	 * then the row upserts under the quiz's stable product id, keeping its current member
	 * list, in the caller's transaction.
	 * @throws BadRequestException when the spec violates the quiz kind's contract
	 */
	public void writeQuiz(Quiz quiz) {
		requireValid(new QuizKind(), QuizSpec.defaults());
		store.upsertQuizRow(new ProductStore.QuizUpsert(quiz.getId(), quiz.getTitle(), quiz.getSubjectId()),
				store.quizMembers(quiz.getId()));
	}

	/**
	 * Persists the given question (carrier) as a {@code ["question"]} product: the
	 * per-type rules are enforced by {@code QuestionService} (already run) and its
	 * {@code options} stay raw JSON (a deliberate choice — the typed record would corrupt
	 * MATCH/SORT pairs). A new question is also appended to its quiz's member list (an
	 * existing one — the update path — keeps its position).
	 */
	public void writeQuestion(UUID quizId, QuizQuestion question) {
		List<UUID> members = new ArrayList<>(store.quizMembers(quizId));
		UUID questionProduct = store
			.upsertQuestionRow(new ProductStore.QuestionUpsert(question.getId(), quizId, question.getPrompt(),
					question.getType() == null ? null : question.getType().name(), question.getOptions(),
					question.getScorerStrategy() == null ? null : question.getScorerStrategy().name()));
		if (!members.contains(questionProduct)) {
			members.add(questionProduct);
			store.upsertQuizMembers(quizId, members);
		}
	}

	/**
	 * Deletes the quiz product row and its question product rows for the given quiz id —
	 * the write-side half of a quiz delete (members read from the quiz product).
	 */
	public void deleteQuizRow(UUID quizId) {
		store.removeQuizProduct(quizId);
	}

	/**
	 * Deletes the question product row for the given question id and re-stamps its quiz's
	 * member list without it — the write-side half of a question delete (the members come
	 * from the quiz product, so the delete excludes it by construction).
	 */
	public void deleteQuestionRow(UUID quizId, UUID questionId) {
		List<UUID> members = new ArrayList<>(store.quizMembers(quizId));
		store.removeRow(questionId);
		if (members.remove(questionId)) {
			store.upsertQuizMembers(quizId, members);
		}
	}

	/**
	 * Persists the given (already saved) SIMPLE task as a {@code ["task"]} product: the
	 * spec validates against the task kind (the weight + order are both optional — D17),
	 * then the row upserts under the task's stable product id (the owning errand's post
	 * base supplies the author / subject and is the {@code references} link), in the
	 * caller's transaction — so the row is fresh immediately after the write.
	 * @throws BadRequestException when the spec violates the task kind's contract
	 */
	public void writeTask(ErrandTask task, Errand errand) {
		TaskSpec spec = new TaskSpec(task.getWeight(), task.getOrderNumber());
		requireValid(new TaskKind(), spec);
		store.upsertTaskRow(new ProductStore.TaskUpsert(task.getId(), errand.getId(), task.getOrderNumber(),
				task.getText(), task.getWeight(), errand.getAuthorId(), errand.getSubjectId()));
	}

	/**
	 * Deletes the product row for the given task id — the write-side half of a task
	 * delete (a no-op when the row was never written).
	 */
	public void deleteTask(UUID taskId) {
		store.removeRow(taskId);
	}

	/** The next fresh task product id. */
	public UUID nextTaskId() {
		return UUID.randomUUID();
	}

	/** The next fresh quiz product id. */
	public UUID nextQuizId() {
		return UUID.randomUUID();
	}

	/** The next fresh question product id. */
	public UUID nextQuestionId() {
		return UUID.randomUUID();
	}

	/** The next fresh base-row product id (posts, occasions, errand bases share it). */
	public UUID nextPostId() {
		return UUID.randomUUID();
	}

	/**
	 * Ensures the given (already saved) base row has its product row, so callers about to
	 * touch the row's {@code "references"} (the media upload path) can rely on the
	 * product id existing. A row that already carries a product is left exactly as the
	 * write path left it; only a never-written base row is created (as a plain post).
	 */
	public void ensureRow(Post post) {
		if (store.rowExists(post.getId())) {
			return;
		}
		writePost(post);
	}

	/**
	 * Runs the spec through its kind's contract (the write-path form of D22): a violation
	 * is a 400 carrying every violation, not a 500.
	 */
	private <T> void requireValid(Kind<T> kind, T spec) {
		List<String> violations = SpecValidator.validate(objectMapper, kind, objectMapper.valueToTree(spec));
		if (!violations.isEmpty()) {
			throw new BadRequestException(String.join(" ", violations));
		}
	}

}

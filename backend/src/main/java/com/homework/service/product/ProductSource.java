package com.homework.service.product;

import com.homework.carrier.ErrandTask;
import com.homework.carrier.Post;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.Subject;
import com.homework.carrier.OccasionRow;
import com.homework.entity.Product;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The product read source — the list/get surfaces (home posts, calendar occasions,
 * subjects, quiz banks and their questions, checklist tasks) read from the
 * {@code product} table into the wire-shaped carriers
 * ({@link Post}/{@link OccasionRow}/{@link Subject}/{@link Quiz}/{@link QuizQuestion}/{@link ErrandTask}),
 * so the enrichment pipelines, visibility rules, mappers and the wire contract are all
 * unchanged.
 *
 * <p>
 * The per-domain reads are implemented by the focused readers {@link PostSource},
 * {@link OccasionSource}, {@link SubjectSource}, {@link QuizSource} and
 * {@link TaskSource} (their shared tolerant JSON/UUID/spec helpers live in
 * {@link ProductReads}); this class is the thin façade that keeps the long-standing
 * single read-surface entry point the rest of the codebase already depends on.
 *
 * <p>
 * Reads are deliberately tolerant — a missing or malformed JSONB section degrades to the
 * null/empty value instead of failing the whole list (D22: the type-safety net is the
 * write path and the test seed).
 */
@Component
public class ProductSource {

	private final PostSource post;

	private final OccasionSource occasion;

	private final SubjectSource subject;

	private final QuizSource quiz;

	private final TaskSource task;

	private final AnswerProofSource answerProof;

	public ProductSource(PostSource post, OccasionSource occasion, SubjectSource subject, QuizSource quiz,
			TaskSource task, AnswerProofSource answerProof) {
		this.post = post;
		this.occasion = occasion;
		this.subject = subject;
		this.quiz = quiz;
		this.task = task;
		this.answerProof = answerProof;
	}

	// ------------------------------------------------------------------
	// Posts
	// ------------------------------------------------------------------

	public List<Post> plainPosts() {
		return post.plainPosts();
	}

	public List<Post> plainPostsBySubject(UUID subjectId) {
		return post.plainPostsBySubject(subjectId);
	}

	public Post plainPostById(UUID id) {
		return post.plainPostById(id);
	}

	public List<Post> plainPostsByIds(Collection<UUID> ids) {
		return post.plainPostsByIds(ids);
	}

	public Post baseRowById(UUID id) {
		return post.baseRowById(id);
	}

	public List<Post> baseRowByIds(Collection<UUID> ids) {
		return post.baseRowByIds(ids);
	}

	public List<Product> rawByIds(Collection<UUID> ids) {
		return post.rawByIds(ids);
	}

	public Set<UUID> errandBaseIds(Collection<UUID> productIds) {
		return post.errandBaseIds(productIds);
	}

	// ------------------------------------------------------------------
	// Occasions
	// ------------------------------------------------------------------

	public List<OccasionRow> occasions() {
		return occasion.occasions();
	}

	public OccasionRow occasionById(UUID id) {
		return occasion.occasionById(id);
	}

	public List<OccasionRow> occasionsByIds(Collection<UUID> ids) {
		return occasion.occasionsByIds(ids);
	}

	// ------------------------------------------------------------------
	// Subjects
	// ------------------------------------------------------------------

	public List<Subject> subjects() {
		return subject.subjects();
	}

	public Subject subjectById(UUID id) {
		return subject.subjectById(id);
	}

	public List<Subject> subjectsNamed(String name) {
		return subject.subjectsNamed(name);
	}

	public Map<UUID, Long> postCountsBySubject() {
		return subject.postCountsBySubject();
	}

	public long postCountForSubject(UUID subjectId) {
		return subject.postCountForSubject(subjectId);
	}

	// ------------------------------------------------------------------
	// Quizzes & questions
	// ------------------------------------------------------------------

	public List<Quiz> quizzes() {
		return quiz.quizzes();
	}

	public Quiz quizById(UUID id) {
		return quiz.quizById(id);
	}

	public int questionCountForQuiz(UUID quizId) {
		return quiz.questionCountForQuiz(quizId);
	}

	public Map<UUID, Integer> questionCountsForQuizzes(Collection<UUID> quizIds) {
		return quiz.questionCountsForQuizzes(quizIds);
	}

	public QuizQuestion questionById(UUID id) {
		return quiz.questionById(id);
	}

	public List<QuizQuestion> questionsByIds(Collection<UUID> ids) {
		return quiz.questionsByIds(ids);
	}

	public List<QuizQuestion> questionsOfQuiz(UUID quizId) {
		return quiz.questionsOfQuiz(quizId);
	}

	// ------------------------------------------------------------------
	// Tasks
	// ------------------------------------------------------------------

	public Map<UUID, List<ErrandTask>> tasksForErrands(Collection<UUID> errandIds) {
		return task.tasksForErrands(errandIds);
	}

	// ------------------------------------------------------------------
	// Answers & proofs (the response-state products)
	// ------------------------------------------------------------------

	public List<Product> answers() {
		return answerProof.answers();
	}

	public List<Product> proofs() {
		return answerProof.proofs();
	}

}

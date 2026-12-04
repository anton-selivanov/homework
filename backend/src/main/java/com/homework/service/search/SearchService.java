package com.homework.service.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.homework.carrier.QuizQuestion;
import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.assignment.AssignmentResponse;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.paging.PagedSection;
import com.homework.dto.post.PostResponse;
import com.homework.dto.quiz.MatchPair;
import com.homework.dto.quiz.QuestionOption;
import com.homework.dto.quiz.QuestionResponse;
import com.homework.dto.quiz.QuizResponse;
import com.homework.dto.record.RecordResponse;
import com.homework.dto.search.SearchAnswer;
import com.homework.dto.search.SearchProof;
import com.homework.dto.search.SearchResponse;
import com.homework.dto.search.SearchTask;
import com.homework.entity.Product;
import com.homework.productkinds.AnswerSpec;
import com.homework.productkinds.ProofSpec;
import com.homework.security.CurrentUser;
import com.homework.service.assignment.AssignmentService;
import com.homework.service.errand.ErrandService;
import com.homework.service.occasion.OccasionService;
import com.homework.service.post.PostListOptions;
import com.homework.service.post.PostService;
import com.homework.service.product.ProductReads;
import com.homework.service.product.ProductSource;
import com.homework.service.quiz.QuestionService;
import com.homework.service.quiz.QuizService;
import com.homework.service.record.RecordService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Cross-domain full-text search over all the content the caller may already see.
 *
 * <p>
 * Reuses the existing read path of each domain (visibility rules and response enrichment
 * are applied exactly as on its own page) and then filters the result in memory by the
 * query — the same "fetch once, filter in memory" approach the errand list uses at this
 * scale of the application.
 *
 * <p>
 * The staff-only sections (errands, quizzes, questions, tasks, answers, proofs,
 * assignments, records) are empty for READER callers — that content is excluded at the
 * source rather than filtered out.
 *
 * <p>
 * A query is case-insensitive and multi-word: every whitespace-separated word must appear
 * somewhere in the title or body of the item. A blank query matches nothing.
 */
@Service
public class SearchService {

	/** The ten searchable domains (an omitted {@code types} set means all of them). */
	private static final Set<String> ALL_TYPES = Set.of("post", "errand", "occasion", "quiz", "question", "task",
			"answer", "proof", "assignment", "record");

	private final PostService postService;

	private final OccasionService occasionService;

	private final ErrandService errandService;

	private final QuizService quizService;

	private final QuestionService questionService;

	private final AssignmentService assignmentService;

	private final RecordService recordService;

	private final ProductSource productSource;

	private final ProductReads productReads;

	public SearchService(PostService postService, OccasionService occasionService, ErrandService errandService,
			QuizService quizService, QuestionService questionService, AssignmentService assignmentService,
			RecordService recordService, ProductSource productSource, ProductReads productReads) {
		this.postService = postService;
		this.occasionService = occasionService;
		this.errandService = errandService;
		this.quizService = quizService;
		this.questionService = questionService;
		this.assignmentService = assignmentService;
		this.recordService = recordService;
		this.productSource = productSource;
		this.productReads = productReads;
	}

	/**
	 * Searches the content the caller can view for the query (a blank query matches
	 * nothing). Each requested domain is matched, then windowed into the requested page
	 * (per domain).
	 * @param options the search parameters (see {@link SearchOptions}).
	 */
	@Transactional(readOnly = true)
	public SearchResponse search(SearchOptions options) {
		List<String> words = parseWords(options.query());
		if (words.isEmpty()) {
			return SearchResponse.empty();
		}
		Set<String> wanted = options.types() == null || options.types().isEmpty() ? ALL_TYPES : options.types();
		boolean staff = CurrentUser.isStaff();

		List<PostResponse> posts = wanted.contains("post") ? filter(
				postService.getAllPosts(new PostListOptions(options.includeErrandReports(), options.includeComments())),
				words, PostResponse::title, PostResponse::content) : List.of();

		List<OccasionResponse> occasions = wanted.contains("occasion") ? filter(occasionService.getAllOccasions(),
				words, OccasionResponse::title, OccasionResponse::description) : List.of();

		// The errand section and its checklist tasks share one errand-list read.
		List<ErrandResponse> errands = staff && (wanted.contains("errand") || wanted.contains("task"))
				? errandService.list(null, null, null, null) : List.of();
		List<ErrandResponse> errandHits = staff && wanted.contains("errand")
				? filter(errands, words, ErrandResponse::title, ErrandResponse::description) : List.of();

		List<SearchTask> tasks = staff && wanted.contains("task")
				? productSource.tasksForErrands(errands.stream().map(ErrandResponse::id).toList())
					.values()
					.stream()
					.flatMap(List::stream)
					.map(t -> new SearchTask(t.getId(), t.getErrandId(), t.getText()))
					.filter(t -> matches(words, t.text(), null))
					.toList()
				: List.of();

		// The quiz section and its questions share one quiz-list read.
		List<QuizResponse> quizzes = staff && (wanted.contains("quiz") || wanted.contains("question"))
				? quizService.listQuizzes() : List.of();
		List<QuizResponse> quizHits = staff && wanted.contains("quiz")
				? filter(quizzes, words, QuizResponse::title, QuizResponse::subjectName) : List.of();

		List<QuestionResponse> questions = staff && wanted.contains("question") ? quizzes.stream()
			.flatMap(quiz -> questionService.listQuestions(quiz.id()).stream())
			.filter(q -> matches(words, q.prompt(), questionOptionsText(q)))
			.toList() : List.of();

		List<SearchAnswer> answers = staff && wanted.contains("answer") ? productSource.answers()
			.stream()
			.map(this::toAnswer)
			.filter(a -> matches(words, a.name(), a.value()))
			.toList() : List.of();

		List<SearchProof> proofs = staff && wanted.contains("proof") ? productSource.proofs()
			.stream()
			.map(p -> new SearchProof(p.getId(), p.getName(), proofNote(p), firstLink(p.getReferences())))
			.filter(p -> matches(words, p.name(), p.note()))
			.toList() : List.of();

		List<AssignmentResponse> assignments = staff && wanted.contains("assignment")
				? filter(assignmentService.listAll(), words, AssignmentResponse::name,
						a -> a.kinds() == null ? "" : String.join(" ", a.kinds()))
				: List.of();

		List<RecordResponse> records = staff && wanted.contains("record") ? filter(recordService.listAll(), words,
				RecordResponse::event, r -> r.details() == null ? "" : r.details().toString()) : List.of();

		return new SearchResponse(PagedSection.of(posts, options.page(), options.size()),
				PagedSection.of(errandHits, options.page(), options.size()),
				PagedSection.of(occasions, options.page(), options.size()),
				PagedSection.of(quizHits, options.page(), options.size()),
				PagedSection.of(questions, options.page(), options.size()),
				PagedSection.of(tasks, options.page(), options.size()),
				PagedSection.of(answers, options.page(), options.size()),
				PagedSection.of(proofs, options.page(), options.size()),
				PagedSection.of(assignments, options.page(), options.size()),
				PagedSection.of(records, options.page(), options.size()));
	}

	/**
	 * The lower-cased, whitespace-separated words of a query (a blank query has none).
	 */
	private static List<String> parseWords(String query) {
		if (query == null) {
			return List.of();
		}
		List<String> words = List.of(query.toLowerCase(Locale.ROOT).trim().split("\\s+"));
		return words.stream().filter(word -> !word.isEmpty()).toList();
	}

	/** Keeps the items whose title + body contain every query word (case-insensitive). */
	private static <T> List<T> filter(List<T> items, List<String> words, Function<T, String> title,
			Function<T, String> body) {
		return items.stream().filter(item -> matches(words, title.apply(item), body.apply(item))).toList();
	}

	private static boolean matches(List<String> words, String title, String body) {
		String haystack = ((title == null ? "" : title) + " " + (body == null ? "" : body)).toLowerCase(Locale.ROOT);
		for (String word : words) {
			if (!haystack.contains(word)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * A submitted-answer product → its search row (prompt, value, linked question +
	 * bank).
	 */
	private SearchAnswer toAnswer(Product product) {
		String value = productReads.readSpecs(AnswerSpec.class, product.getSpecs(), AnswerSpec.defaults()).value();
		UUID questionId = firstLink(product.getReferences());
		UUID quizId = null;
		if (questionId != null) {
			// questionsByIds is the tolerant batched read (a vanished question has no
			// bank).
			List<QuizQuestion> found = productSource.questionsByIds(List.of(questionId));
			if (!found.isEmpty()) {
				quizId = found.get(0).getQuizId();
			}
		}
		return new SearchAnswer(product.getId(), product.getName(), value, questionId, quizId);
	}

	/** The note of a proof product (null for a note-less proof). */
	private String proofNote(Product product) {
		return productReads.readSpecs(ProofSpec.class, product.getSpecs(), ProofSpec.defaults()).note();
	}

	/**
	 * The single link an answer/proof product carries ({@code references.links[0]} — its
	 * question, or the evidence post); null when absent or malformed (tolerant read,
	 * D22).
	 */
	private UUID firstLink(String referencesJson) {
		JsonNode references = productReads.readTree(referencesJson);
		String id = references.path("links").path(0).asText(null);
		if (id == null || id.isBlank()) {
			return null;
		}
		try {
			return UUID.fromString(id);
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

	/**
	 * The question options text (the scored items + match/sort pairs), for the haystack.
	 */
	private static String questionOptionsText(QuestionResponse question) {
		StringBuilder text = new StringBuilder();
		if (question.options() != null) {
			for (QuestionOption option : question.options()) {
				text.append(option.text()).append(" ");
			}
		}
		if (question.matchPairs() != null) {
			for (MatchPair pair : question.matchPairs()) {
				text.append(pair.left()).append(" ").append(pair.right()).append(" ");
			}
		}
		return text.toString();
	}

}

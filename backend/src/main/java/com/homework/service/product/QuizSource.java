package com.homework.service.product;

import com.fasterxml.jackson.databind.JsonNode;
import com.homework.entity.Product;
import com.homework.carrier.Quiz;
import com.homework.carrier.QuizQuestion;
import com.homework.carrier.QuizQuestionType;
import com.homework.carrier.ScorerStrategy;
import com.homework.exception.ResourceNotFoundException;
import com.homework.repository.ProductRepository;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The read of the quiz-bank surface from the {@code product} table: quizzes (kinds
 * {@code ["quiz"]}) and their questions (kinds {@code ["question"]}, the quiz's
 * {@code references.members}) as wire-shaped {@link Quiz}/{@link QuizQuestion} carriers.
 * Tolerant by design (D22).
 */
@Component
public class QuizSource {

	private final ProductRepository productRepository;

	private final ProductReads reads;

	public QuizSource(ProductRepository productRepository, ProductReads reads) {
		this.productRepository = productRepository;
		this.reads = reads;
	}

	/**
	 * All quizzes (kinds {@code ["quiz"]}) as wire-shaped {@link Quiz} entities, natural
	 * order (id ascending).
	 */
	public List<Quiz> quizzes() {
		List<Product> products = productRepository.findByKindContaining(reads.kindJson("quiz"));
		List<Quiz> out = new ArrayList<>();
		for (Product p : products) {
			out.add(toQuiz(p));
		}
		out.sort(Comparator.comparing(Quiz::getId, Comparator.nullsLast(Comparator.naturalOrder())));
		return out;
	}

	/**
	 * A single quiz by product id (a missing id — or a non-quiz row — is a 404). A direct
	 * by-id fetch + kind check instead of loading every quiz and scanning it.
	 */
	public Quiz quizById(UUID id) {
		Product product = productRepository.findById(id).orElse(null);
		if (product == null || !reads.containsText(product.getKinds(), "quiz")) {
			throw new ResourceNotFoundException("Quiz not found with id: " + id);
		}
		return toQuiz(product);
	}

	/**
	 * The number of questions in a quiz (the size of its {@code references.members}); 0
	 * when absent.
	 */
	public int questionCountForQuiz(UUID quizId) {
		return membersOf(quizId).size();
	}

	/**
	 * Batch question counts keyed by quiz id — one map + one fetch instead of one
	 * members-parse per quiz. Quizzes without a product (or with no members) are absent
	 * (callers default to 0).
	 */
	public Map<UUID, Integer> questionCountsForQuizzes(Collection<UUID> quizIds) {
		if (quizIds == null || quizIds.isEmpty()) {
			return Map.of();
		}
		List<Product> products = productRepository.findByIdIn(new ArrayList<>(quizIds));
		Map<UUID, Integer> out = new HashMap<>();
		for (Product p : products) {
			out.put(p.getId(), membersOfProduct(p).size());
		}
		return out;
	}

	/**
	 * A single question by id (a missing id is a 404); the carrier carries its owning
	 * quiz's id (the quiz whose members list holds it), {@code null} when the question is
	 * unbanked.
	 */
	public QuizQuestion questionById(UUID id) {
		List<QuizQuestion> found = questionsByIds(List.of(id));
		if (found.isEmpty()) {
			throw new ResourceNotFoundException("Question not found with id: " + id);
		}
		return found.get(0);
	}

	/**
	 * The given questions by id (ids that are missing, or not question rows, are dropped
	 * silently — the batched-read contract).
	 */
	public List<QuizQuestion> questionsByIds(Collection<UUID> ids) {
		if (ids == null || ids.isEmpty()) {
			return List.of();
		}
		Map<UUID, Product> byId = new HashMap<>();
		for (Product p : productRepository.findByIdIn(new ArrayList<>(ids))) {
			byId.put(p.getId(), p);
		}
		List<QuizQuestion> out = new ArrayList<>();
		for (UUID id : ids) {
			if (byId.get(id) == null) {
				continue;
			}
			QuizQuestion question = materializeQuestion(byId.get(id), id);
			UUID owner = ownerQuizIdOf(id);
			if (owner != null) {
				question.setQuizId(owner);
			}
			out.add(question);
		}
		return out;
	}

	/**
	 * The quiz's questions (its {@code references.members}, in member order) as
	 * wire-shaped {@link QuizQuestion} entities carrying the quiz's id.
	 */
	public List<QuizQuestion> questionsOfQuiz(UUID quizId) {
		Product quiz = productRepository.findById(quizId).orElse(null);
		if (quiz == null) {
			return List.of();
		}
		List<UUID> memberIds = memberIdsOf(quiz);
		if (memberIds.isEmpty()) {
			return List.of();
		}
		List<Product> questions = productRepository.findByIdIn(memberIds);
		// Keep the member order (the quiz's question order) — the fetch order is not it.
		Map<UUID, Product> byId = new HashMap<>();
		for (Product p : questions) {
			byId.put(p.getId(), p);
		}
		List<QuizQuestion> out = new ArrayList<>();
		for (UUID memberId : memberIds) {
			Product p = byId.get(memberId);
			if (p == null) {
				continue;
			}
			QuizQuestion question = materializeQuestion(p, memberId);
			question.setQuizId(quizId);
			out.add(question);
		}
		return out;
	}

	/**
	 * The id of the quiz whose {@code references.members} hold the given question product
	 * — the question→quiz edge (the product model keeps it on the quiz side);
	 * {@code null} when no quiz claims the question.
	 */
	private UUID ownerQuizIdOf(UUID questionProductId) {
		for (Product quiz : productRepository.findByKindContaining(reads.kindJson("quiz"))) {
			if (memberIdsOf(quiz).contains(questionProductId)) {
				return quiz.getId();
			}
		}
		return null;
	}

	/**
	 * One {@code ["question"]} product row → its wire-shaped {@link QuizQuestion} carrier
	 * (the body is the prompt, the type/options/scorer the registry specs).
	 */
	private QuizQuestion materializeQuestion(Product p, UUID id) {
		QuizQuestion question = new QuizQuestion();
		question.setId(id);
		question.setPrompt(p.getBody());
		JsonNode specs = reads.readTree(p.getSpecs());
		question
			.setType(reads.enumOrDefault(specs.path("type").asText(), QuizQuestionType.CHOICE, QuizQuestionType.class));
		JsonNode options = specs.path("options");
		if (!options.isMissingNode() && !options.isNull()) {
			question.setOptions(options.toString());
		}
		question.setScorerStrategy(reads.enumOrDefault(specs.path("scorer").asText(), ScorerStrategy.PARTIAL_CREDIT,
				ScorerStrategy.class));
		return question;
	}

	/**
	 * The question product ids of the given quiz, in member order (empty when absent).
	 */
	private List<UUID> membersOf(UUID quizId) {
		Product quiz = productRepository.findById(quizId).orElse(null);
		return quiz == null ? List.of() : memberIdsOf(quiz);
	}

	/** The question product ids of this quiz product, in member order. */
	private List<UUID> membersOfProduct(Product quiz) {
		return memberIdsOf(quiz);
	}

	/**
	 * Parses {@code references} ({@code {members: [{id, order}]}}) into the member
	 * product ids ordered by their {@code order} (unparsable members are skipped —
	 * tolerant read).
	 */
	private List<UUID> memberIdsOf(Product quiz) {
		JsonNode references = reads.readTree(quiz.getReferences());
		JsonNode members = references.path("members");
		if (!members.isArray()) {
			return List.of();
		}
		List<Map.Entry<Integer, UUID>> ordered = new ArrayList<>();
		int position = 0;
		for (JsonNode member : members) {
			UUID id = reads.uuidOf(member.path("id"));
			if (id != null) {
				int order = member.path("order").asInt(position);
				ordered.add(Map.entry(order, id));
				position++;
			}
		}
		ordered.sort(Comparator.comparingInt(Map.Entry::getKey));
		List<UUID> out = new ArrayList<>(ordered.size());
		for (Map.Entry<Integer, UUID> e : ordered) {
			out.add(e.getValue());
		}
		return out;
	}

	/** One {@code ["quiz"]} product row → its wire-shaped {@link Quiz} carrier. */
	private Quiz toQuiz(Product p) {
		Quiz quiz = new Quiz();
		quiz.setId(p.getId());
		quiz.setTitle(p.getName());
		quiz.setSubjectId(reads.subjectProductOf(p).orElse(null));
		return quiz;
	}

}

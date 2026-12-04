package com.homework.carrier;

/**
 * A single question in a {@link Quiz} bank. {@code options} holds the scored items
 * (CHOICE answer options or TEXT keywords) as a JSONB array of {@code {text, score}}
 * objects; {@code scorerStrategy} decides how the matched items' weights combine.
 *
 * <p>
 * A plain carrier, not an entity: the bank is product-primary, so the row lives as a
 * {@code ["question"]} product (prompt = name, type/options/scorer = specs) and its id is
 * the product UUID. The carrier keeps the wire shape (id/quizId/prompt/type/options/
 * scorerStrategy) the scorers, the take/submit pipelines and the wire consume.
 */
public class QuizQuestion {

	private java.util.UUID id;

	private java.util.UUID quizId;

	private String prompt;

	private QuizQuestionType type;

	/**
	 * The question's scored items as a JSON array of {@code {text, score}} objects. For
	 * CHOICE these are the answer options; for TEXT the scored keywords. Each item
	 * carries a 0.0–1.0 weight; {@link #scorerStrategy} decides how the matched items'
	 * weights combine into one score.
	 */
	private String options;

	/** How the matched items' scores combine into a 0.0–1.0 question score. */
	private ScorerStrategy scorerStrategy;

	public java.util.UUID getId() {
		return id;
	}

	public void setId(java.util.UUID id) {
		this.id = id;
	}

	public java.util.UUID getQuizId() {
		return quizId;
	}

	public void setQuizId(java.util.UUID quizId) {
		this.quizId = quizId;
	}

	public String getPrompt() {
		return prompt;
	}

	public void setPrompt(String prompt) {
		this.prompt = prompt;
	}

	public QuizQuestionType getType() {
		return type;
	}

	public void setType(QuizQuestionType type) {
		this.type = type;
	}

	public String getOptions() {
		return options;
	}

	public void setOptions(String options) {
		this.options = options;
	}

	public ScorerStrategy getScorerStrategy() {
		return scorerStrategy;
	}

	public void setScorerStrategy(ScorerStrategy scorerStrategy) {
		this.scorerStrategy = scorerStrategy;
	}

}

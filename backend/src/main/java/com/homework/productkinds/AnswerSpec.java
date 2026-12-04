package com.homework.productkinds;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The governed {@code specs} for the {@code answer} kind (see {@code docs/DATA_MODEL.md}
 * §4.2): the learner's response itself — the free text (TEXT) or the chosen option
 * (CHOICE). The "about which question" edge is a {@code references} link
 * (product→product), not a specs field (D9: person-edges typed, thing-edges data).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AnswerSpec(String value) {

	/** An empty answer: the value was not supplied (still a valid row). */
	public static AnswerSpec defaults() {
		return new AnswerSpec(null);
	}

}

package com.homework.productkinds;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The governed {@code specs} for the {@code proof} kind (see {@code docs/DATA_MODEL.md}
 * §4.2): the learner's evidence for one habit tick — an optional free-text {@code note}.
 * The evidence itself (the proof post / evidence file) is a {@code references} link
 * (product→product), not a specs field (D9: person-edges typed, thing-edges data).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProofSpec(String note) {

	/** A note-less proof (still a valid row — the evidence link carries the fact). */
	public static ProofSpec defaults() {
		return new ProofSpec(null);
	}

}

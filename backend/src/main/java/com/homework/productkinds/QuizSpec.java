package com.homework.productkinds;

/**
 * The governed {@code specs} for the {@code quiz} kind (see {@code docs/DATA_MODEL.md}
 * §4.2). A quiz has no per-kind flesh of its own: its composition is the
 * {@code references.members} list ({@code [{id, order}]} of {@code question} product
 * ids), its subject filing is the {@code subjects} column, and its shuffle flag lives on
 * the administering assignment (Phase 3). The spec is therefore the empty document
 * ({@code {}}) — a kind can grow its fields later without a schema change.
 */
public record QuizSpec() {

	/** The default quiz spec: the empty document. */
	public static QuizSpec defaults() {
		return new QuizSpec();
	}

}

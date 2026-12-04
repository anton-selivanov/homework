package com.homework.productkinds;

import java.util.List;

/**
 * The {@code quiz} kind: a composed creation — a reusable bank of {@code question}
 * members, composed via {@code references.members} ({@code [{id, order}]} of question
 * product ids; see {@code docs/DATA_MODEL.md} §4.2). No per-kind specs (see
 * {@link QuizSpec}); no media/links of its own.
 */
public final class QuizKind implements Kind<QuizSpec> {

	@Override
	public String id() {
		return "quiz";
	}

	@Override
	public QuizSpec specs() {
		return QuizSpec.defaults();
	}

	@Override
	public MemberSpec members() {
		return MemberSpec.required(List.of("question"));
	}

	@Override
	public Refs references() {
		return Refs.noEdges();
	}

	@Override
	public Workflow workflow() {
		return Workflows.publish();
	}

	@Override
	public Permissions perms() {
		return Perms.editorWritesReaderResponds();
	}

}

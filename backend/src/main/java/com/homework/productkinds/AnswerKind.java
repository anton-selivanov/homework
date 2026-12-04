package com.homework.productkinds;

/**
 * The {@code answer} kind: the assignee's response to one question — an atomic product
 * (see {@code docs/DATA_MODEL.md}). The value lives in {@code specs} ({@code { value }});
 * the question it answers is a {@code references} link (product→product); the author is
 * the person who gave it (the assignee). One per answered question on a take; a re-submit
 * adds new ones — the record it accompanies is append-only (P6/D8).
 */
public final class AnswerKind implements Kind<AnswerSpec> {

	@Override
	public String id() {
		return "answer";
	}

	@Override
	public AnswerSpec specs() {
		return AnswerSpec.defaults();
	}

	@Override
	public MemberSpec members() {
		return MemberSpec.none();
	}

	@Override
	public Refs references() {
		return Refs.linksOnly();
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

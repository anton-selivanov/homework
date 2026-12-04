package com.homework.productkinds;

/**
 * The {@code question} kind: an atomic scored question — the prompt is the product
 * {@code body}, the answer key + scoring live in {@code specs} (see
 * {@code docs/DATA_MODEL.md} §4.2, §5.2). Atomic, so no members (a quiz composes them via
 * {@code references.members}).
 */
public final class QuestionKind implements Kind<QuestionSpec> {

	@Override
	public String id() {
		return "question";
	}

	@Override
	public QuestionSpec specs() {
		return QuestionSpec.defaults();
	}

	@Override
	public MemberSpec members() {
		return MemberSpec.none();
	}

	@Override
	public Refs references() {
		return Refs.mediaAndLinks();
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

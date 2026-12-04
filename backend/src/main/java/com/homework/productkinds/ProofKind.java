package com.homework.productkinds;

/**
 * The {@code proof} kind: the assignee's evidence for one recurring (habit) completion —
 * an atomic product (see {@code docs/DATA_MODEL.md}). The optional note lives in
 * {@code specs} ({@code { note }}); the evidence post it points at is a
 * {@code references} link (product→product); the author is the person who ticked the
 * habit. One per habit tick; the record it accompanies (event {@code completion}, the
 * streak in {@code details}) is append-only (P6/D8).
 */
public final class ProofKind implements Kind<ProofSpec> {

	@Override
	public String id() {
		return "proof";
	}

	@Override
	public ProofSpec specs() {
		return ProofSpec.defaults();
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

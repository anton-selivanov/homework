package com.homework.productkinds;

/**
 * The {@code subject} kind: a taxonomy node — its color/order/visibility flag live in
 * {@code specs} (see {@code docs/DATA_MODEL.md} §4.2). No members and no media of its
 * own; the subject→subject hierarchy is a {@code references} link edge, not a column
 * (§4.2 note).
 */
public final class SubjectKind implements Kind<SubjectSpec> {

	@Override
	public String id() {
		return "subject";
	}

	@Override
	public SubjectSpec specs() {
		return SubjectSpec.defaults();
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

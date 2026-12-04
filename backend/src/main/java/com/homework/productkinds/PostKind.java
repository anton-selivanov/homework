package com.homework.productkinds;

/**
 * The {@code post} kind: an atomic creation — markdown {@code body} + optional media and
 * links (see {@code docs/DATA_MODEL.md} §4.2, §5.2). Atomic, so no members.
 */
public final class PostKind implements Kind<PostSpec> {

	@Override
	public String id() {
		return "post";
	}

	@Override
	public PostSpec specs() {
		return PostSpec.defaults();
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

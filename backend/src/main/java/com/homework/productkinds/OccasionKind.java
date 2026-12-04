package com.homework.productkinds;

/**
 * The {@code occasion} kind: a calendar event — a time window plus color/location in
 * {@code specs} (see {@code docs/DATA_MODEL.md} §4.2, §5.2). Atomic, so no members; media
 * may serve as its image, links are not a first-class need.
 */
public final class OccasionKind implements Kind<OccasionSpec> {

	@Override
	public String id() {
		return "occasion";
	}

	@Override
	public OccasionSpec specs() {
		return OccasionSpec.defaults();
	}

	@Override
	public MemberSpec members() {
		return MemberSpec.none();
	}

	@Override
	public Refs references() {
		return Refs.mediaOnly();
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

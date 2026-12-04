package com.homework.productkinds;

/**
 * The {@code task} kind: one SIMPLE checklist item (see {@code docs/DATA_MODEL.md}) — an
 * atomic product under its errand's {@code task-do} assignment. The task's text is the
 * product {@code name}; the {@code weight} + {@code order} live in {@code specs} (see
 * {@code docs/DATA_MODEL.md} §4.2, §5.2). The owning errand's post base is a
 * {@code references} link (product→product, the question→quiz edge shape); the per-task
 * state (done/proof) stays on the assignment's append-only records (P6/D8).
 */
public final class TaskKind implements Kind<TaskSpec> {

	@Override
	public String id() {
		return "task";
	}

	@Override
	public TaskSpec specs() {
		return TaskSpec.defaults();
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

package com.homework.productkinds;

/**
 * A kind: the schema for one object type's {@code specs}, its allowed members and
 * references, its workflow, and its permissions (see {@code docs/DATA_MODEL.md} §5).
 *
 * <p>
 * ProductTypeRegistry are plain Java types on the backend — the JVM owns the shape, the
 * backend validates against it, and a change is a rebuild (no DSL, no runtime plugin
 * loading). One kind = one self-contained type + a line in the
 * {@link ProductTypeRegistry} registry: a limited blast radius by design.
 *
 * @param <T> the governed spec type (plain Java types, serialized to the {@code specs}
 * JSONB column)
 */
public interface Kind<T> {

	/** Stable identifier, e.g. {@code "quiz"}, {@code "post"}. */
	String id();

	/** The governed spec contract (defaults / labels) for this kind. */
	T specs();

	/**
	 * For composed kinds: which member kinds are allowed. {@link MemberSpec#none()} for
	 * atomic kinds.
	 */
	MemberSpec members();

	/** Allowed thing-edges (media, links) on the object's {@code references}. */
	Refs references();

	/** A shared, reusable workflow — never re-derived per kind. */
	Workflow workflow();

	/** A shared permission matrix — never re-derived per kind. */
	Permissions perms();

}

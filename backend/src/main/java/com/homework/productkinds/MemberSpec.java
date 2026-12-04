package com.homework.productkinds;

import java.util.List;

/**
 * The allowed member kinds for a composed kind (e.g. a quiz is composed of
 * {@code question} members).
 *
 * @param kinds the allowed member kind ids (empty when no members allowed)
 * @param required whether a composed instance must have at least one member
 */
public record MemberSpec(List<String> kinds, boolean required) {

	public MemberSpec {
		kinds = List.copyOf(kinds);
	}

	/** Atomic kinds: no members allowed at all. */
	public static MemberSpec none() {
		return new MemberSpec(List.of(), false);
	}

	/** Composed kinds: at least one member of an allowed kind is required. */
	public static MemberSpec required(List<String> kinds) {
		return new MemberSpec(kinds, true);
	}
}

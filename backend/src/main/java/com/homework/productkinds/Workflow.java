package com.homework.productkinds;

import java.util.List;
import java.util.Set;

/**
 * A reusable state workflow: the ordered states of an object and the legal transitions
 * between them. Shared across kinds (see {@link Workflows}) rather than re-derived per
 * kind.
 *
 * @param initial the state a new object starts in (must be one of {@code states})
 * @param states the ordered workflow states
 * @param transitions the allowed directed state pairs
 */
public record Workflow(String initial, List<String> states, Set<String[]> transitions) {

	public Workflow {
		states = List.copyOf(states);
		transitions = Set.copyOf(transitions);
	}

	public Workflow(String initial, List<String> states, String[]... transitions) {
		this(initial, states, Set.of(transitions));
	}

	/** Whether moving {@code from} → {@code to} is a legal transition. */
	public boolean canTransition(String from, String to) {
		if (!states.contains(from) || !states.contains(to)) {
			return false;
		}
		for (String[] pair : transitions) {
			if (pair[0].equals(from) && pair[1].equals(to)) {
				return true;
			}
		}
		return false;
	}
}

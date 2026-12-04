package com.homework.productkinds;

import java.util.List;
import java.util.Set;

/**
 * Shared, reusable workflows — kinds reference these instead of re-declaring their own
 * (D32).
 */
public final class Workflows {

	private Workflows() {
	}

	/** The shared content lifecycle: draft → published → retired. */
	public static Workflow publish() {
		return new Workflow("draft", List.of("draft", "published", "retired"),
				Set.of(new String[] { "draft", "published" }, new String[] { "published", "retired" }));
	}

}

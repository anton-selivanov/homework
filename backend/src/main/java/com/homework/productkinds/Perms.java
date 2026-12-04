package com.homework.productkinds;

import java.util.Map;

/**
 * Shared permission matrices — kinds reference these instead of re-declaring their own
 * (D32).
 */
public final class Perms {

	private Perms() {
	}

	/** The shared content matrix: editor+ writes, reader views and responds. */
	public static Permissions editorWritesReaderResponds() {
		return Permissions.of(Map.of("create", "editor", "edit", "editor", "view", "reader", "respond", "reader"));
	}

}

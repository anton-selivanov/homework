package com.homework.util;

import java.util.Map;

/**
 * Small map helpers shared by the entity → response enrichment paths, so the one-line
 * null-key guard is written once instead of duplicated in every service that maps ids to
 * display names.
 */
public final class Maps {

	private Maps() {
	}

	/**
	 * Safe {@link Map#get} — returns {@code null} for a {@code null} key (immutable maps
	 * such as {@link Map#of()} throw on a null key).
	 */
	public static <K, V> V getOrNull(Map<K, V> map, K key) {
		return key == null ? null : map.get(key);
	}

}

package com.homework.util;

import java.util.function.Consumer;

/**
 * Helpers for applying partial-update (PUT) request fields.
 *
 * <p>
 * The single, shared PUT convention used by every content service:
 * <ul>
 * <li>a {@code null} field is left unchanged (it was not supplied);</li>
 * <li>a non-null value overwrites the current value;</li>
 * <li>for <b>required</b> string fields, a blank value is also ignored, so a partial
 * update can never blank a required column.</li>
 * </ul>
 *
 * <p>
 * Centralised here so {@code PostService}, {@code SubjectService} and
 * {@code OccasionService} all apply identical semantics instead of hand-rolling per-field
 * {@code if} blocks that can drift apart. See the "Partial updates" section of
 * {@code backend/ARCHITECTURE.md}.
 */
public final class PartialUpdate {

	private PartialUpdate() {
	}

	/**
	 * Applies {@code value} to {@code setter} only when it is non-null and non-blank. Use
	 * for required ({@code NOT NULL}) string fields such as a subject's name/color, a
	 * post's title/content, or an occasion's title.
	 */
	public static void required(String value, Consumer<String> setter) {
		if (value != null && !value.isBlank()) {
			setter.accept(value);
		}
	}

	/**
	 * Applies {@code value} to {@code setter} only when it is non-null. Use for optional
	 * fields and non-string fields (an {@code Instant}, an {@code Integer}, a reference
	 * id, ...); a {@code null} value means "no change".
	 */
	public static <T> void present(T value, Consumer<T> setter) {
		if (value != null) {
			setter.accept(value);
		}
	}

}

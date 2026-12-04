package com.homework.productkinds;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * The governed {@code specs} for the {@code subject} kind (see {@code docs/DATA_MODEL.md}
 * §4.2): the subject's per-kind flesh — {@code color} (the subject's calendar color),
 * {@code order} (the optional display order; absent when unset) and {@code parent} (the
 * parent-subject visibility flag). Subject hierarchy (subject→subject) is a
 * {@code references} edge, not a specs field (§4.2).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SubjectSpec(String color, Integer order, boolean parent) {

	/** The default subject spec: no color/order, not a parent subject. */
	public static SubjectSpec defaults() {
		return new SubjectSpec(null, null, false);
	}

}

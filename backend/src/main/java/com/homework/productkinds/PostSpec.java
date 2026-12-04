package com.homework.productkinds;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/**
 * The governed {@code specs} for the {@code post} kind (see {@code docs/DATA_MODEL.md}
 * §4.2): {@code { tags:[], related:[] }} — often empty. {@code related} may carry product
 * ids the post points at; both lists stay data (thing-edges are data, D9).
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PostSpec(List<String> tags, List<String> related) {

	public PostSpec {
		tags = tags == null ? List.of() : List.copyOf(tags);
		related = related == null ? List.of() : List.copyOf(related);
	}

	/** The default post spec: no tags, no related references. */
	public static PostSpec defaults() {
		return new PostSpec(List.of(), List.of());
	}

}

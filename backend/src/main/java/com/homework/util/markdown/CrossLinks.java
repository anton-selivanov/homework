package com.homework.util.markdown;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure helpers for the internal markdown cross-links (the app's "SmartLinks") that
 * reference another item by its id.
 *
 * <p>
 * Posts, errands and occasions all carry markdown content (a post's {@code content}, an
 * errand's or occasion's {@code description}) that may embed links to any other item:
 * {@code [label](/posts/45)}, {@code [label](/errands/123)} and
 * {@code [label](/schedule/occasion?occasionId=4)}. These three shapes are the single
 * source of truth on the frontend (see {@code SmartLink.tsx}); this parser mirrors them
 * so the backend can resolve the same links without depending on the frontend.
 *
 * <p>
 * No Spring dependencies — trivially unit-testable (the sibling {@link MarkdownMedia} is
 * the equivalent helper for markdown image links).
 */
public final class CrossLinks {

	/** The kinds of item an internal cross-link may point at. */
	public enum Kind {

		POST, ERRAND, OCCASION

	}

	/**
	 * An internal cross-link: a link of a known {@link Kind} to a specific item
	 * {@code id}.
	 */
	public record Link(Kind kind, UUID id) {
	}

	private static final Pattern POST = Pattern
		.compile("\\]\\(/posts/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\)");

	private static final Pattern ERRAND = Pattern
		.compile("\\]\\(/errands/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\)");

	private static final Pattern OCCASION = Pattern.compile(
			"\\]\\(/schedule/occasion\\?occasionId=([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\)");

	private CrossLinks() {
	}

	/** Returns the distinct internal cross-links referenced in the markdown content. */
	public static Set<Link> links(String content) {
		Set<Link> links = new LinkedHashSet<>();
		if (content == null) {
			return links;
		}
		collect(links, content, POST, Kind.POST);
		collect(links, content, ERRAND, Kind.ERRAND);
		collect(links, content, OCCASION, Kind.OCCASION);
		return links;
	}

	private static void collect(Set<Link> out, String content, Pattern pattern, Kind kind) {
		Matcher m = pattern.matcher(content);
		while (m.find()) {
			out.add(new Link(kind, UUID.fromString(m.group(1))));
		}
	}

}

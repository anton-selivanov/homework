package com.homework.util.markdown;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.homework.util.markdown.CrossLinks.Kind;

/**
 * Pure helpers for the {@code [Re](...)} link that marks a post as a comment (a "child"
 * post) on another entity.
 *
 * <p>
 * A comment is a plain post whose content <em>starts</em> with a markdown link of the
 * form {@code [Re](/posts/N)}, {@code [Re](/errands/N)} or
 * {@code [Re](/schedule/occasion?occasionId=N)}. The link is visible and editable by the
 * user; removing it (or changing the label) turns the comment back into a regular post.
 * This is the same "soft crosslink" pattern as errand reports
 * ({@link com.homework.service.awareness.reports.ReportGrammar}), but with a
 * <em>visible</em> link instead of an invisible marker.
 *
 * <p>
 * The link must appear at the very start of the content (optional leading whitespace is
 * tolerated). This anchors the grammar to a single, well-defined position and avoids
 * false positives from incidental {@code [Re](...)} links in the body.
 *
 * <p>
 * No Spring dependencies — trivially unit-testable (the siblings {@link CrossLinks} and
 * {@link PostContentAnalyzer} follow the same pattern).
 */
public final class ReGrammar {

	/** The label of the comment link. The user types/edits this; the robot parses it. */
	public static final String LINK_LABEL = "Re";

	/** The target the comment link points at (a post, errand, or occasion). */
	public record ReTarget(Kind kind, UUID id) {

		/**
		 * The kind as a lowercase string for API responses ("post", "errand",
		 * "occasion").
		 */
		public String kindString() {
			return kind.name().toLowerCase();
		}

	}

	private static final Pattern POST = Pattern.compile(
			"\\A\\s*\\[Re\\]\\(/posts/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\)");

	private static final Pattern ERRAND = Pattern.compile(
			"\\A\\s*\\[Re\\]\\(/errands/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\)");

	private static final Pattern OCCASION = Pattern.compile(
			"\\A\\s*\\[Re\\]\\(/schedule/occasion\\?occasionId=([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\)");

	private ReGrammar() {
	}

	/**
	 * Whether the content is a comment (carries a {@code [Re](...)} link at the start).
	 */
	public static boolean isComment(String content) {
		return content != null && reTarget(content) != null;
	}

	/**
	 * The target a comment post points at, or {@code null} when it is not a comment.
	 */
	public static ReTarget reTarget(String content) {
		if (content == null) {
			return null;
		}
		String stripped = content.stripLeading();
		Matcher m = POST.matcher(stripped);
		if (m.find()) {
			return new ReTarget(Kind.POST, UUID.fromString(m.group(1)));
		}
		m = ERRAND.matcher(stripped);
		if (m.find()) {
			return new ReTarget(Kind.ERRAND, UUID.fromString(m.group(1)));
		}
		m = OCCASION.matcher(stripped);
		if (m.find()) {
			return new ReTarget(Kind.OCCASION, UUID.fromString(m.group(1)));
		}
		return null;
	}

	/**
	 * The markdown comment link for the given target, e.g. {@code [Re](/posts/42)}.
	 */
	public static String reLinkFor(Kind kind, UUID id) {
		return switch (kind) {
			case POST -> "[Re](/posts/" + id + ")";
			case ERRAND -> "[Re](/errands/" + id + ")";
			case OCCASION -> "[Re](/schedule/occasion?occasionId=" + id + ")";
		};
	}

}

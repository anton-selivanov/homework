package com.homework.service.awareness.reports;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The marker that identifies an errand auto-report post, and the
 * {@code [Proof](/posts/N)} link a report uses to reference the post that evidences
 * completion.
 *
 * <p>
 * An errand auto-report is a plain post the system generates (one per SIMPLE task change,
 * QUIZ pass, or HABIT streak) and updates in place. There is <em>no</em> hard association
 * table between errands and their report posts — the relationship is a <em>soft
 * crosslink</em>: the report post's content carries an invisible machine marker pinning
 * it to its errand, alongside a visible markdown smartlink the frontend renders (see
 * {@code SmartLink}).
 *
 * <p>
 * This class is the single source of truth for the marker/proof <em>grammar</em>: it only
 * parses and formats the marker and proof link. It is pure and dependency-free, so both
 * the report index ({@link ReportIndex}) and the mapper can share it without pulling in
 * any entity or Spring type. Rendering a full report body lives in
 * {@link ReportRenderer}.
 */
public final class ReportGrammar {

	/** Prefix of the invisible machine marker that flags a post as an errand report. */
	public static final String MARKER_PREFIX = "<!-- errand-report:";

	private static final Pattern MARKER = Pattern.compile(
			"\\A\\s*<!--\\s*errand-report:([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\s*-->");

	private static final Pattern PROOF_LINK = Pattern
		.compile("\\[Proof]\\(/posts/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})\\)");

	private ReportGrammar() {
	}

	/**
	 * Whether the post content is an errand auto-report (carries the marker at the
	 * start).
	 */
	public static boolean isReportPost(String content) {
		return content != null && content.stripLeading().startsWith(MARKER_PREFIX);
	}

	/**
	 * The errand id a report post is pinned to, or {@code null} when it is not a report.
	 */
	public static UUID reportErrandId(String content) {
		if (content == null) {
			return null;
		}
		Matcher matcher = MARKER.matcher(content.stripLeading());
		return matcher.find() ? UUID.fromString(matcher.group(1)) : null;
	}

	/**
	 * The invisible marker that pins a report post to a specific errand (unique per id).
	 */
	public static String markerFor(UUID errandId) {
		return MARKER_PREFIX + errandId + " -->";
	}

	/**
	 * Extracts the proof post id from a report's content (the
	 * {@code [Proof](/posts/{id})} link), or {@code null} when absent.
	 */
	public static UUID proofPostId(String content) {
		if (content == null) {
			return null;
		}
		Matcher m = PROOF_LINK.matcher(content);
		return m.find() ? UUID.fromString(m.group(1)) : null;
	}

	/**
	 * The markdown proof link {@code [Proof](/posts/{id})} that
	 * {@link #proofPostId(String)} parses back into a post id.
	 */
	public static String proofLinkFor(UUID proofPostId) {
		return "[Proof](/posts/" + proofPostId + ")";
	}

}

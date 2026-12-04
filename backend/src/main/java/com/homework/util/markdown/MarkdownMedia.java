package com.homework.util.markdown;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure helpers for markdown image links ({@code ![alt](url)}).
 *
 * <p>
 * Used by the media self-heal rules to detect and remove dangling image references (links
 * whose file no longer has a backing {@code media} row). No Spring dependencies —
 * trivially unit-testable.
 */
public final class MarkdownMedia {

	/**
	 * Matches a markdown image: {@code ![alt](url)} where the url is a single run of
	 * non-{@code )} characters (no whitespace — the app only ever stores plain paths such
	 * as {@code /uploads/media/<id>.<ext>}).
	 */
	private static final Pattern IMAGE = Pattern.compile("!\\[[^\\]]*\\]\\(([^)\\s]+)\\)");

	private MarkdownMedia() {
	}

	/** Returns the distinct image URLs referenced in the markdown content. */
	public static Set<String> imageUrls(String content) {
		Set<String> urls = new LinkedHashSet<>();
		if (content == null) {
			return urls;
		}
		Matcher m = IMAGE.matcher(content);
		while (m.find()) {
			urls.add(m.group(1).trim());
		}
		return urls;
	}

	/**
	 * Returns the image URLs in {@code content} that are NOT present in {@code knownUrls}
	 * — i.e. the dangling references to be pruned.
	 *
	 * <p>
	 * External absolute {@code http(s)} URLs are never considered dangling: they are
	 * plain markdown embeds (e.g. a YouTube video) stored directly in content and never
	 * have a backing {@code media} row. Only local upload references are candidates for
	 * pruning.
	 */
	public static Set<String> danglingImageRefs(String content, Set<String> knownUrls) {
		Set<String> dangling = new LinkedHashSet<>();
		for (String url : imageUrls(content)) {
			if (isExternalUrl(url)) {
				continue;
			}
			if (!knownUrls.contains(url)) {
				dangling.add(url);
			}
		}
		return dangling;
	}

	/** True for absolute {@code http://} / {@code https://} URLs (external embeds). */
	private static boolean isExternalUrl(String url) {
		String u = url.trim();
		return u.startsWith("http://") || u.startsWith("https://");
	}

	/**
	 * Removes the image links whose URL is in {@code urlsToRemove}, preserving all other
	 * text (including surrounding whitespace) verbatim.
	 */
	public static String removeImageRefs(String content, Set<String> urlsToRemove) {
		if (content == null || urlsToRemove == null || urlsToRemove.isEmpty()) {
			return content;
		}
		StringBuilder out = new StringBuilder(content.length());
		Matcher m = IMAGE.matcher(content);
		int pos = 0;
		while (m.find()) {
			out.append(content, pos, m.start());
			if (!urlsToRemove.contains(m.group(1).trim())) {
				out.append(m.group());
			}
			pos = m.end();
		}
		out.append(content, pos, content.length());
		return out.toString();
	}

}

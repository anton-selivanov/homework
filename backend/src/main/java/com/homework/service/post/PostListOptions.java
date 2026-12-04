package com.homework.service.post;

/**
 * Read options for the post-list endpoints: which optional post classes are included. One
 * parameter object keeps the call sites readable and lets options grow without adding
 * another boolean (or overload) to the service API.
 */
public record PostListOptions(boolean includeErrandReports, boolean includeComments) {

	/** The home-page default: no errand auto-reports, no comments. */
	public static final PostListOptions DEFAULT = new PostListOptions(false, false);

}

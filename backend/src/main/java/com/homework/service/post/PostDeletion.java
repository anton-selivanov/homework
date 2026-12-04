package com.homework.service.post;

import org.springframework.stereotype.Component;

import com.homework.service.awareness.ContentModel;
import com.homework.service.awareness.reports.ReportService;
import java.util.UUID;

/**
 * The post-deletion cascade. A post is the most-embedded object in the graph (media,
 * cross-links, report pins, habit/task proof references), so its removal is kept in one
 * place — mirroring how the errand domain isolates its cascade in {@code ErrandDeletion}.
 *
 * <p>
 * The caller ({@link PostService}) still owns the not-found / permission checks and the
 * audit log; this only performs the cascade itself.
 */
@Component
public class PostDeletion {

	private final PostMediaService postMediaService;

	private final ReportService reportService;

	private final ContentModel contentIndex;

	public PostDeletion(PostMediaService postMediaService, ReportService reportService, ContentModel contentIndex) {
		this.postMediaService = postMediaService;
		this.reportService = reportService;
		this.contentIndex = contentIndex;
	}

	/**
	 * Deletes a post and everything that references it: its media (files removed), its
	 * report/habit/task consequences (via the report service), its row, and its index
	 * entries. Media and report state are handled before the row is removed.
	 */
	public void cascade(UUID id) {
		postMediaService.deleteAllForPost(id);
		// The product row is deleted by the caller (PostService.deletePost) right after
		// this cascade — the base row is the product row.
		reportService.onPostDeleted(id);
		contentIndex.removePost(id);
	}

}

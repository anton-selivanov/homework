package com.homework.service.errand;

import com.homework.service.awareness.ContentModel;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.post.PostMediaService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * The explicit delete cascade for an errand: every child row is removed before the parent
 * (SIMPLE tasks — the QUIZ link is a shared, reusable bank and is NOT removed), the
 * errand's auto-report posts are deleted, and finally the errand row itself and its
 * cross-link contribution. (The work history — quiz takes, habit ticks, checklist state —
 * lives in the append-only {@code record} table and outlives the errand by design, P6.)
 *
 * <p>
 * Kept out of {@link ErrandService} so the CRUD service stays focused on validation,
 * lookup and audit, and the (otherwise only exercisable through a full delete) cascade is
 * a self-contained, independently testable unit.
 */
@Component
public class ErrandDeletion {

	/**
	 * The checklist read: the errand's {@code ["task"]} product rows (the cascade removes
	 * the product rows — the shared write-path delete).
	 */
	private final ProductSource productSource;

	private final ProductWrites productWrites;

	private final ReportService reportService;

	private final ContentModel contentIndex;

	private final PostMediaService postMediaService;

	public ErrandDeletion(ProductSource productSource, ProductWrites productWrites, ReportService reportService,
			ContentModel contentIndex, PostMediaService postMediaService) {
		this.productSource = productSource;
		this.productWrites = productWrites;
		this.reportService = reportService;
		this.contentIndex = contentIndex;
		this.postMediaService = postMediaService;
	}

	/**
	 * Removes every child row of {@code id}, then the errand itself (order-sensitive:
	 * children before parent, reports before cross-link cleanup).
	 */
	public void cascade(UUID id) {
		// Explicit cascade: remove every child row before the parent. The quiz the errand
		// points at (errand.quiz_id) is a shared, reusable bank and is NOT removed. The
		// checklist's ["task"] product rows are removed via the shared write-path delete.
		productSource.tasksForErrands(List.of(id))
			.getOrDefault(id, List.of())
			.forEach(task -> productWrites.deleteTask(task.getId()));
		reportService.deleteReportsForErrand(id);
		postMediaService.deleteAllForPost(id);
		// The base row (id space, media home, content-search home) goes with the errand:
		// the caller (ErrandService.delete) removes the product row via
		// productWrites.deletePostRow(id).
		contentIndex.removeErrand(id);
	}

}

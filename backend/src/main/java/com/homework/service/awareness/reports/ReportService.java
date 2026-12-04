package com.homework.service.awareness.reports;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.errand.ErrandTaskResponse;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandTask;
import com.homework.carrier.Post;
import com.homework.carrier.User;
import com.homework.service.assignment.ErrandSource;
import com.homework.security.CurrentUser;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.ContentModel;
import com.homework.service.errand.TaskState;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.HabitStateRecorder;
import com.homework.service.record.RecordEvents;
import com.homework.service.record.RecordStateReader;
import com.homework.service.record.TaskStateRecorder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The errand auto-report: a plain {@link Post} the system generates and updates in place
 * whenever an errand's work changes (a SIMPLE task change, a QUIZ submission, or a HABIT
 * completion). The errand→post association is a <em>soft crosslink</em> — the post
 * content carries the {@link ReportGrammar} marker; there is no hard FK or link table.
 *
 * <p>
 * Owns the report lifecycle: creating/refreshing the report (its author is the errand's
 * assignee, the person who did the work), the latest-report id for the detail page, the
 * feed's owner/assignee scoping, deleting an errand's reports on delete, and reverting a
 * habit when its proof post is deleted. The "which post links to this errand" lookups are
 * delegated to the {@link ReportIndex} (report pins) and the generic smartlinks index
 * (the report post's own outgoing smartlinks), so no content scan runs per request.
 */
@Service
public class ReportService {

	private final ErrandSource errandSource;

	private final ProductSource productSource;

	private final ProductWrites productWrites;

	private final RecordStateReader stateReader;

	private final AuditService auditService;

	private final QuizReportAssembler quizReportAssembler;

	private final ReportIndex reportIndex;

	private final ContentModel contentIndex;

	private final ObjectMapper objectMapper;

	private final TaskStateRecorder taskStateRecorder;

	private final HabitStateRecorder habitStateRecorder;

	public ReportService(ErrandSource errandSource, ProductSource productSource, ProductWrites productWrites,
			RecordStateReader stateReader, AuditService auditService, QuizReportAssembler quizReportAssembler,
			ReportIndex reportIndex, ContentModel contentIndex, ObjectMapper objectMapper,
			TaskStateRecorder taskStateRecorder, HabitStateRecorder habitStateRecorder) {
		this.errandSource = errandSource;
		this.productSource = productSource;
		this.productWrites = productWrites;
		this.stateReader = stateReader;
		this.auditService = auditService;
		this.quizReportAssembler = quizReportAssembler;
		this.reportIndex = reportIndex;
		this.contentIndex = contentIndex;
		this.objectMapper = objectMapper;
		this.taskStateRecorder = taskStateRecorder;
		this.habitStateRecorder = habitStateRecorder;
	}

	/**
	 * Creates (or refreshes) the errand's report post so it mirrors the current task
	 * checklist. Each task's done/proof state is reassembled from the errand's instance
	 * row (the task rows no longer carry it).
	 */
	@Transactional
	public Post upsertSimpleReport(Errand errand) {
		// The task products on this errand's base, already specs.order-sorted.
		List<ErrandTask> tasks = productSource.tasksForErrands(List.of(errand.getId()))
			.getOrDefault(errand.getId(), List.of());
		Map<UUID, TaskState> stateByTask = taskStateByTask(errand.getId());
		List<ErrandTaskResponse> responses = new ArrayList<>();
		for (ErrandTask task : tasks) {
			TaskState state = stateByTask.getOrDefault(task.getId(), new TaskState(task.getId(), false, null));
			responses.add(new ErrandTaskResponse(task.getId(), task.getText(), Boolean.TRUE.equals(state.done()),
					task.getWeight(), state.proofId()));
		}
		return upsert(errand, ReportRenderer.buildSimpleContent(errand, responses));
	}

	/**
	 * The task-state entries (the record model's state view — the newest {@code state}
	 * record's array).
	 */
	private Map<UUID, TaskState> taskStateByTask(UUID errandId) {
		return TaskState.parse(stateReader.taskStateArray(errandId), objectMapper)
			.stream()
			.filter(state -> state.id() != null)
			.collect(Collectors.toMap(TaskState::id, Function.identity(), (first, second) -> first));
	}

	/**
	 * Creates (or refreshes) the errand's report post so it mirrors the latest quiz
	 * attempts and scores.
	 */
	@Transactional
	public Post upsertQuizReport(Errand errand) {
		List<RecordStateReader.Submission> submissions = stateReader.submissions(Set.of(errand.getId()))
			.getOrDefault(errand.getId(), List.of());
		String fullSummary = ReportRenderer.buildQuizContent(errand, submissions);
		String detail = submissions.isEmpty() ? "" : quizReportAssembler.buildDetail(submissions.get(0), errand);
		// Keep the marker (first line) at the top, then the detail section, then the
		// heading + stats.
		int firstNewline = fullSummary.indexOf('\n');
		String marker = firstNewline >= 0 ? fullSummary.substring(0, firstNewline + 1) : fullSummary;
		String rest = firstNewline >= 0 ? fullSummary.substring(firstNewline + 1) : "";
		return upsert(errand, marker + detail + rest);
	}

	/**
	 * Creates (or refreshes) the errand's report post so it mirrors the current habit
	 * streak.
	 */
	@Transactional
	public Post upsertHabitReport(Errand errand, UUID proofPostId) {
		RecordStateReader.HabitState state = stateReader.habitStates(Set.of(errand.getId())).get(errand.getId());
		return upsert(errand, ReportRenderer.buildHabitContent(errand, state, proofPostId));
	}

	/**
	 * Shared upsert for every report kind: resolve the errand's newest report via the
	 * {@link ReportIndex} and refresh it in place (creating one when there is none), then
	 * audit the change. The report post's own outgoing smartlink is also refreshed in the
	 * generic {@link ReferenceIndex}.
	 */
	private Post upsert(Errand errand, String content) {
		UUID existingId = reportIndex.latestReportPostId(errand.getId());
		Post report = existingId == null ? null : nullIfMissing(existingId);
		boolean created = report == null;
		if (created) {
			report = new Post();
			// The report post's UUID id is a fresh UUID.
			report.setId(productWrites.nextPostId());
			report.setCreatedAt(Instant.now());
		}
		report.setAuthorId(resolveAuthor(errand));
		report.setSubjectId(errand.getSubjectId());
		report.setTitle(errand.getTitle());
		report.setContent(content);
		report.setUpdatedAt(Instant.now());
		// The product row is the write.
		productWrites.writePost(report);
		Post saved = report;
		contentIndex.upsertPost(saved.getId(), saved.getCreatedAt(), content);
		auditService.log(AuditAction.ERRAND_REPORT_UPDATE, "Errand report " + (created ? "created" : "updated")
				+ ": errand=" + errand.getId() + " post=" + saved.getId());
		return saved;
	}

	/** A base row by id, or {@code null} when absent (the no-throw read). */
	private Post nullIfMissing(UUID id) {
		try {
			return productSource.baseRowById(id);
		}
		catch (RuntimeException e) {
			return null;
		}
	}

	/** The newest report post id for an errand, or {@code null} when it has none. */
	@Transactional(readOnly = true)
	public UUID latestReportPostId(UUID errandId) {
		return errandId == null ? null : reportIndex.latestReportPostId(errandId);
	}

	/** The errand a report post is pinned to, or {@code null} when it is not a report. */
	@Transactional(readOnly = true)
	public UUID reportErrandOf(UUID postId) {
		return postId == null ? null : reportIndex.reportErrandOf(postId);
	}

	/** Whether the post is an errand auto-report (it carries the marker). */
	@Transactional(readOnly = true)
	public boolean isReportPost(UUID postId) {
		return postId != null && reportIndex.isReportPost(postId);
	}

	/** Latest report post id per errand (used by the batched enricher). */
	@Transactional(readOnly = true)
	public Map<UUID, UUID> latestReportPostIds(List<UUID> errandIds) {
		return reportIndex.latestReportPostIds(errandIds);
	}

	/**
	 * The proof post id referenced by each errand's latest report (the
	 * {@code [Proof](/posts/{id})} markdown link).
	 */
	@Transactional(readOnly = true)
	public Map<UUID, UUID> latestProofPostIds(List<UUID> errandIds) {
		return reportIndex.latestProofPostIds(errandIds);
	}

	/**
	 * The report post ids the current viewer may see: those pinned to an errand the
	 * viewer owns or is assigned to. Empty for guests and for anyone who is neither owner
	 * nor assignee of any errand (a READER, who can be neither).
	 */
	@Transactional(readOnly = true)
	public Set<UUID> reportPostIdsForViewer() {
		User me = CurrentUser.currentOrNull();
		if (me == null) {
			return Set.of();
		}
		Set<UUID> myErrandIds = new HashSet<>();
		for (Errand e : errandSource.all()) {
			if (me.getId().equals(e.getAuthorId()) || me.getId().equals(e.getAssigneeId())) {
				myErrandIds.add(e.getId());
			}
		}
		if (myErrandIds.isEmpty()) {
			return Set.of();
		}
		return reportIndex.reportPostIdsForErrands(myErrandIds);
	}

	/**
	 * Deletes every report post pinned to an errand (the errand-delete cascade). Each
	 * report post's outgoing links are also dropped from the generic smartlinks index.
	 */
	@Transactional
	public void deleteReportsForErrand(UUID errandId) {
		for (UUID postId : reportIndex.reportPostIds(errandId)) {
			// The product row is the delete.
			productWrites.deletePostRow(postId);
			contentIndex.removePost(postId);
		}
	}

	/**
	 * Handles the report-side consequences of a post being deleted, so the post domain
	 * does not have to know the rules: if the post was an errand report, revert the habit
	 * it implied; otherwise, if it was a habit's latest proof, revert that habit, and
	 * clear any task's optional proof link pointing at it. (Index cleanup is the caller's
	 * job, via {@link ContentModel}.)
	 */
	@Transactional
	public void onPostDeleted(UUID postId) {
		if (postId == null) {
			return;
		}
		if (isReportPost(postId)) {
			UUID errandId = reportErrandOf(postId);
			if (errandId != null) {
				resetHabitOnReportDeleted(errandId);
			}
		}
		else {
			resetHabitOnProofDeleted(postId);
			clearTaskProofForPost(postId);
		}
	}

	/**
	 * Clears any task's proof link pointing at a deleted post. The task's {@code done}
	 * state is left untouched — a proof is optional evidence, not the work itself. The
	 * checklist state is the record model's state view, so each affected errand's newest
	 * state array is re-recorded with the offending entry's {@code proofId} nulled
	 * (entries for other posts are preserved).
	 */
	@Transactional
	public void clearTaskProofForPost(UUID postId) {
		if (postId == null) {
			return;
		}
		for (UUID errandId : stateReader.errandsReferencingProof(postId)) {
			List<TaskState> states = TaskState.parse(stateReader.taskStateArray(errandId), objectMapper)
				.stream()
				.map(state -> Objects.equals(state.proofId(), postId) ? new TaskState(state.id(), state.done(), null)
						: state)
				.toList();
			// The detail read derives the checklist's done/proof state from the newest
			// state record — re-record the rewritten array in the caller's transaction
			// (the ErrandTaskService.recordState pattern).
			taskStateRecorder.recordTaskState(errandId, doerOf(errandId), TaskState.write(states, objectMapper));
		}
	}

	/** The report's author: the assignee who did the work, with sensible fallbacks. */
	private Long resolveAuthor(Errand errand) {
		if (errand.getAssigneeId() != null) {
			return errand.getAssigneeId();
		}
		if (errand.getAuthorId() != null) {
			return errand.getAuthorId();
		}
		User me = CurrentUser.currentOrNull();
		return me != null ? me.getId() : null;
	}

	/**
	 * Resets the habit state when its report (proof) post is deleted, so the "done today"
	 * flag reverts and the student can re-complete.
	 */
	@Transactional
	public void resetHabitOnReportDeleted(UUID errandId) {
		RecordStateReader.HabitState state = stateReader.habitStates(Set.of(errandId)).get(errandId);
		if (state != null) {
			// The "done today" reset is an append-only `reset` record (NOT a `state` one
			// —
			// the tick-day derivation counts state/completion days, and the reset
			// un-completes this day), in the caller's transaction.
			habitStateRecorder.recordHabitState(errandId, doerOf(errandId), state.currentStreak().doubleValue(),
					state.longestStreak(), RecordEvents.RESET, true, null);
		}
	}

	/**
	 * The doer of the errand (the record's typed person edge) — the errand's assignee;
	 * null for an unresolvable errand or assignee.
	 */
	private Long doerOf(UUID errandId) {
		if (errandId == null) {
			return null;
		}
		Errand errand = errandSource.byId(errandId);
		return errand == null ? null : errand.getAssigneeId();
	}

	/**
	 * Reverts the habit of the errand whose latest report references the given proof post
	 * (resolved via the {@link ReportIndex}), so deleting a student's proof post undoes
	 * "done today".
	 */
	@Transactional
	public void resetHabitOnProofDeleted(UUID proofPostId) {
		if (proofPostId == null) {
			return;
		}
		UUID errandId = reportIndex.errandWithProofPost(proofPostId);
		if (errandId != null) {
			resetHabitOnReportDeleted(errandId);
		}
	}

}

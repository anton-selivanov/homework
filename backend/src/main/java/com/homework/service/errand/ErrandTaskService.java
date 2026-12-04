package com.homework.service.errand;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.errand.TaskRequest;
import com.homework.dto.errand.TaskToggleRequest;
import com.homework.carrier.Errand;
import com.homework.carrier.ErrandKind;
import com.homework.carrier.ErrandTask;
import com.homework.exception.BadRequestException;
import com.homework.exception.ResourceNotFoundException;
import com.homework.security.ErrandSeal;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import com.homework.service.awareness.reports.ReportService;
import com.homework.service.product.ProductSource;
import com.homework.service.product.ProductWrites;
import com.homework.service.record.RecordStateReader;
import com.homework.service.record.TaskStateRecorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * The SIMPLE errand kind: its ordered checklist of tasks. Adding a task is only allowed
 * on a SIMPLE errand; toggling and deleting a task require that the task actually belongs
 * to the errand (404 otherwise).
 *
 * <p>
 * The task rows themselves carry only their static data (order, text, weight). Each
 * task's state — its done flag and optional proof post id — is the record model's
 * checklist state: an append-only {@code state} record carrying a {@code TaskState}
 * array, the newest one being the current state ({@link RecordStateReader}). Every
 * mutation reads the current state, applies the change, re-records the array, then
 * refreshes the report.
 */
@Service
public class ErrandTaskService {

	private static final Logger log = LoggerFactory.getLogger(ErrandTaskService.class);

	private final ErrandLookup lookup;

	private final ErrandEnricher enricher;

	/**
	 * The read source: the checklist the service looks up and orders comes from the
	 * {@code ["task"]} products.
	 */
	private final ProductSource productSource;

	private final RecordStateReader stateReader;

	private final AuditService auditService;

	private final ReportService reportService;

	private final TaskStateRecorder taskStateRecorder;

	/**
	 * The write path: the task create/update/delete persist their {@code ["task"]}
	 * product rows at write time.
	 */
	private final ProductWrites productWrites;

	private final ObjectMapper objectMapper;

	public ErrandTaskService(ErrandLookup lookup, ErrandEnricher enricher, ProductSource productSource,
			RecordStateReader stateReader, AuditService auditService, ReportService reportService,
			TaskStateRecorder taskStateRecorder, ProductWrites productWrites, ObjectMapper objectMapper) {
		this.lookup = lookup;
		this.enricher = enricher;
		this.productSource = productSource;
		this.stateReader = stateReader;
		this.auditService = auditService;
		this.reportService = reportService;
		this.taskStateRecorder = taskStateRecorder;
		this.productWrites = productWrites;
		this.objectMapper = objectMapper;
	}

	@Transactional
	public ErrandResponse addTask(UUID errandId, TaskRequest req) {
		Errand errand = lookup.requireKind(errandId, ErrandKind.SIMPLE);
		// Adding a task edits the checklist — sealed for a non-owner assignee
		// (toggling the existing tasks, however, is the work and stays open).
		ErrandSeal.assertCanEdit(errand);
		int nextOrder = productSource.tasksForErrands(List.of(errandId)).getOrDefault(errandId, List.of()).size();
		// The task's UUID id is a fresh UUID; the write path owns it.
		UUID id = productWrites.nextTaskId();
		ErrandTask task = new ErrandTask();
		task.setId(id);
		task.setErrandId(errandId);
		task.setOrderNumber(nextOrder);
		task.setText(req.text());
		task.setWeight(req.weight() != null && req.weight() > 0 ? req.weight() : 1);
		// Persist the task's product row at write time (the write path owns it).
		productWrites.writeTask(task, errand);
		// Record the new task in the checklist state (not done, no proof yet).
		withState(errand, id, s -> new TaskState(s.id(), false, s.proofId()));
		auditService.log(AuditAction.ERRAND_TASK_ADD, "Task added to errand " + errandId + ": id=" + id);
		log.info("Task added to errand {}: id={}", errandId, id);
		reportService.upsertSimpleReport(errand);
		return enricher.enrichOne(errand);
	}

	@Transactional
	public ErrandResponse toggleTask(UUID errandId, UUID taskId, TaskToggleRequest req) {
		if (req.done() == null && req.weight() == null) {
			throw new BadRequestException("Provide at least one of: done, or weight");
		}
		Errand errand = lookup.require(errandId);
		ErrandTask task = requireTask(errandId, taskId);
		if (req.weight() != null) {
			task.setWeight(req.weight() > 0 ? req.weight() : 1);
			// The weight is a specs field — re-sync the product row so the read path
			// sees it.
			productWrites.writeTask(task, errand);
		}
		if (req.done() != null) {
			withState(errand, taskId, s -> new TaskState(s.id(), req.done(), s.proofId()));
		}
		auditService.log(AuditAction.ERRAND_TASK_UPDATE, "Task " + taskId + " on errand " + errandId + " updated (done="
				+ req.done() + ", weight=" + req.weight() + ")");
		reportService.upsertSimpleReport(errand);
		return enricher.enrichOne(errand);
	}

	/** Links an existing post as this task's proof (404 if the post is missing). */
	@Transactional
	public ErrandResponse linkTaskProof(UUID errandId, UUID taskId, UUID postId) {
		Errand errand = lookup.require(errandId);
		requireTask(errandId, taskId);
		// baseRowById carries the 404 contract.
		productSource.baseRowById(postId);
		withState(errand, taskId, s -> new TaskState(s.id(), s.done(), postId));
		auditService.log(AuditAction.ERRAND_TASK_UPDATE,
				"Task " + taskId + " on errand " + errandId + " proof set to post " + postId);
		reportService.upsertSimpleReport(errand);
		return enricher.enrichOne(errand);
	}

	/** Removes a task's linked proof (the task's done state is left as-is). */
	@Transactional
	public ErrandResponse unlinkTaskProof(UUID errandId, UUID taskId) {
		Errand errand = lookup.require(errandId);
		requireTask(errandId, taskId);
		withState(errand, taskId, s -> new TaskState(s.id(), s.done(), null));
		auditService.log(AuditAction.ERRAND_TASK_UPDATE,
				"Task " + taskId + " on errand " + errandId + " proof removed");
		reportService.upsertSimpleReport(errand);
		return enricher.enrichOne(errand);
	}

	@Transactional
	public ErrandResponse deleteTask(UUID errandId, UUID taskId) {
		Errand errand = lookup.require(errandId);
		// Removing a task edits the checklist — sealed for a non-owner assignee.
		ErrandSeal.assertCanEdit(errand);
		requireTask(errandId, taskId);
		// Remove the task's product row (the write-side half of the delete).
		productWrites.deleteTask(taskId);
		removeState(errand, taskId);
		auditService.log(AuditAction.ERRAND_TASK_DELETE, "Task " + taskId + " removed from errand " + errandId);
		reportService.upsertSimpleReport(errand);
		return enricher.enrichOne(errand);
	}

	/**
	 * The task the given errand owns (404 when the errand has no such task — the
	 * checklist reads from the {@code ["task"]} products).
	 */
	private ErrandTask requireTask(UUID errandId, UUID taskId) {
		return productSource.tasksForErrands(List.of(errandId))
			.getOrDefault(errandId, List.of())
			.stream()
			.filter(task -> Objects.equals(task.getId(), taskId))
			.findFirst()
			.orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + taskId));
	}

	/**
	 * The checklist's current task states (the record model's state view — the newest
	 * {@code state} record's array).
	 */
	private List<TaskState> currentStates(Errand errand) {
		return TaskState.parse(stateReader.taskStateArray(errand.getId()), objectMapper);
	}

	/**
	 * Replaces (or inserts) the {@code taskId} entry in the checklist's current state
	 * array, applying {@code transform} to the existing entry (or a not-done default if
	 * absent), and re-records the array.
	 */
	private void withState(Errand errand, UUID taskId, UnaryOperator<TaskState> transform) {
		List<TaskState> states = new ArrayList<>(currentStates(errand));
		if (states.stream().noneMatch(s -> Objects.equals(s.id(), taskId))) {
			states.add(new TaskState(taskId, false, null));
		}
		states.replaceAll(s -> Objects.equals(s.id(), taskId) ? transform.apply(s) : s);
		recordState(errand, states);
	}

	/**
	 * Drops the {@code taskId} entry from the checklist's current state array (no-op if
	 * absent).
	 */
	private void removeState(Errand errand, UUID taskId) {
		List<TaskState> states = currentStates(errand).stream().filter(s -> !Objects.equals(s.id(), taskId)).toList();
		recordState(errand, states);
	}

	/**
	 * Re-records the checklist's current state array as one append-only {@code state}
	 * record — the record is the state.
	 */
	private void recordState(Errand errand, List<TaskState> states) {
		taskStateRecorder.recordTaskState(errand.getId(), errand.getAssigneeId(),
				TaskState.write(states, objectMapper));
	}

}

package com.homework.controller;

import com.homework.dto.errand.ErrandResponse;
import java.util.UUID;
import com.homework.dto.errand.TaskProofRequest;
import com.homework.dto.errand.TaskRequest;
import com.homework.dto.errand.TaskToggleRequest;
import com.homework.security.RolePolicy;
import com.homework.service.errand.ErrandTaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for a SIMPLE errand's checklist tasks: add, toggle, delete, and
 * link/unlink a task's proof post.
 *
 * <p>
 * Staff-only (EDITOR/ADMIN), like the sibling errand controllers — see
 * {@link ErrandController} for the shared policy note.
 */
@RestController
@RequestMapping("/api/errand")
@Tag(name = "Errand Tasks", description = "Staff-only SIMPLE errand checklist tasks and their proof links")
public class ErrandTaskController {

	private final ErrandTaskService taskService;

	public ErrandTaskController(ErrandTaskService taskService) {
		this.taskService = taskService;
	}

	@PostMapping("/{id}/task")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Add a task", description = "Appends a checklist task to a SIMPLE errand")
	@ApiResponse(responseCode = "200", description = "Task added")
	@ApiResponse(responseCode = "404", description = "Errand not found or not SIMPLE")
	public ErrandResponse addTask(@PathVariable UUID id, @Valid @RequestBody TaskRequest request) {
		return taskService.addTask(id, request);
	}

	@PutMapping("/{id}/task/{taskId}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Toggle a task", description = "Sets a task's done state")
	@ApiResponse(responseCode = "200", description = "Task updated")
	@ApiResponse(responseCode = "404", description = "Task not found")
	public ErrandResponse toggleTask(@PathVariable UUID id, @PathVariable UUID taskId,
			@Valid @RequestBody TaskToggleRequest request) {
		return taskService.toggleTask(id, taskId, request);
	}

	@DeleteMapping("/{id}/task/{taskId}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Delete a task", description = "Removes a task from a SIMPLE errand")
	@ApiResponse(responseCode = "200", description = "Task removed")
	@ApiResponse(responseCode = "404", description = "Task not found")
	public ErrandResponse deleteTask(@PathVariable UUID id, @PathVariable UUID taskId) {
		return taskService.deleteTask(id, taskId);
	}

	@PutMapping("/{id}/task/{taskId}/proof")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Link a task proof", description = "Links an existing post as a SIMPLE task's proof")
	@ApiResponse(responseCode = "200", description = "Proof linked")
	@ApiResponse(responseCode = "404", description = "Task or proof post not found")
	public ErrandResponse linkTaskProof(@PathVariable UUID id, @PathVariable UUID taskId,
			@Valid @RequestBody TaskProofRequest request) {
		return taskService.linkTaskProof(id, taskId, request.proofId());
	}

	@DeleteMapping("/{id}/task/{taskId}/proof")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Unlink a task proof", description = "Removes a SIMPLE task's linked proof post")
	@ApiResponse(responseCode = "200", description = "Proof removed")
	@ApiResponse(responseCode = "404", description = "Task not found")
	public ErrandResponse unlinkTaskProof(@PathVariable UUID id, @PathVariable UUID taskId) {
		return taskService.unlinkTaskProof(id, taskId);
	}

}

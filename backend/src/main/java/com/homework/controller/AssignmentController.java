package com.homework.controller;

import com.homework.dto.assignment.AssignmentResponse;
import com.homework.dto.paging.PagedResponse;
import com.homework.security.RolePolicy;
import com.homework.service.assignment.AssignmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Read API for {@code assignment} rows (the 5-table model's ticket table, see
 * {@code docs/DATA_MODEL.md} §4.3) — a kind/assignee-filtered paged list and a get-by-id.
 * Staff-only (the errand domain is staff-only); reads only — the errand write path is the
 * single writer of the ticket.
 */
@RestController
@RequestMapping("/api/assignment")
@Tag(name = "Assignments", description = "Read access to the 5-table model's assignment rows (staff-only)")
public class AssignmentController {

	private final AssignmentService assignmentService;

	public AssignmentController(AssignmentService assignmentService) {
		this.assignmentService = assignmentService;
	}

	@GetMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Get assignments (paged)",
			description = "Retrieves assignments ordered by creation date descending. Optional ?kind= "
					+ "filter (exact match on the row's kinds list, e.g. habit · quiz-take · task-do) and "
					+ "?assignee= filter (the person holding the ticket). "
					+ "Paged: ?page= (0-based, default 0) and ?size= (default 10, max 100).")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved a page of assignments")
	public PagedResponse<AssignmentResponse> getAssignments(@RequestParam(required = false) String kind,
			@RequestParam(required = false) Long assignee, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size) {
		return assignmentService.list(kind, assignee, page, size);
	}

	@GetMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Get assignment by ID", description = "Retrieves a single assignment by its unique ID")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved assignment")
	@ApiResponse(responseCode = "404", description = "Assignment not found")
	public AssignmentResponse getAssignmentById(@PathVariable UUID id) {
		return assignmentService.get(id);
	}

	@GetMapping("/legacy/{legacyId}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Get assignment by base product ID",
			description = "Retrieves a single assignment by its base product id — the errand's "
					+ "post base (the wire-contract id the frontend navigates and writes by)")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved assignment")
	@ApiResponse(responseCode = "404", description = "No assignment maps to this base id")
	public AssignmentResponse getAssignmentByLegacyId(@PathVariable UUID legacyId) {
		return assignmentService.getByBaseProductId(legacyId);
	}

}

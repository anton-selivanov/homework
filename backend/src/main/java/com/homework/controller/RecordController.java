package com.homework.controller;

import com.homework.dto.paging.PagedResponse;
import com.homework.dto.record.RecordResponse;
import com.homework.security.RolePolicy;
import com.homework.service.record.RecordService;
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
 * Read API for {@code record} rows (the 5-table model's autofact table, see
 * {@code docs/DATA_MODEL.md} §4.4) — an event/actor-filtered paged list and a get-by-id.
 * Staff-only (like the errand reads the records describe); reads only — records are
 * append-only (P6).
 */
@RestController
@RequestMapping("/api/record")
@Tag(name = "Records", description = "Read access to the 5-table model's record rows (staff-only)")
public class RecordController {

	private final RecordService recordService;

	public RecordController(RecordService recordService) {
		this.recordService = recordService;
	}

	@GetMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Get records (paged)",
			description = "Retrieves records ordered by occurrence date descending. Optional ?event= "
					+ "filter (exact fact name, e.g. score · submission · completion), ?actor= "
					+ "filter (the person who acted) and ?assignment= filter (the assignment the "
					+ "fact's details name). " + "Paged: ?page= (0-based, default 0) and ?size= (default 10, max 100).")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved a page of records")
	public PagedResponse<RecordResponse> getRecords(@RequestParam(required = false) String event,
			@RequestParam(required = false) Long actor, @RequestParam(required = false) UUID assignment,
			@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
		return recordService.list(event, actor, assignment, page, size);
	}

	@GetMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Get record by ID", description = "Retrieves a single record by its unique ID")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved record")
	@ApiResponse(responseCode = "404", description = "Record not found")
	public RecordResponse getRecordById(@PathVariable UUID id) {
		return recordService.get(id);
	}

}

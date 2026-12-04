package com.homework.controller;

import com.homework.dto.paging.PagedResponse;
import com.homework.dto.errand.ErrandCreateRequest;
import com.homework.dto.errand.ErrandResponse;
import com.homework.dto.errand.ErrandUpdateRequest;
import com.homework.carrier.ErrandKind;
import com.homework.security.RolePolicy;
import com.homework.service.errand.ErrandService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for the errand itself (core CRUD): listing, create, partial update,
 * delete, and archive/unarchive.
 *
 * <p>
 * Every endpoint is staff-only (EDITOR/ADMIN): this is an internal tool, and the person
 * who must act on an errand is themselves staff. READERs and guests get 403/401 here.
 *
 * <p>
 * The kind-specific sub-resources live in sibling controllers under the same base path:
 * {@link ErrandTaskController} (SIMPLE tasks), {@link ErrandQuizController} (QUIZ), and
 * {@link ErrandHabitController} (HABIT).
 */
@RestController
@RequestMapping("/api/errand")
@Tag(name = "Errands", description = "Staff-only errand core: list, get, create, update, delete, archive")
public class ErrandController {

	private final ErrandService errandService;

	public ErrandController(ErrandService errandService) {
		this.errandService = errandService;
	}

	@GetMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "List errands (paged)",
			description = "Retrieves errands. Optional filters: kind, subjectId, ownerId, assigneeId, "
					+ "archived (true/false; omitted = both). Optional ?sort=dueDate (due date ascending, "
					+ "no due date last, ties newest-first); default is newest first. "
					+ "Paged: ?page= (0-based, default 0) and ?size= (default 10, max 100).")
	@ApiResponse(responseCode = "200", description = "Errands returned (paged)")
	public PagedResponse<ErrandResponse> list(@RequestParam(required = false) ErrandKind kind,
			@RequestParam(required = false) UUID subjectId, @RequestParam(required = false) Long ownerId,
			@RequestParam(required = false) Long assigneeId, @RequestParam(required = false) Boolean archived,
			@RequestParam(required = false) String sort, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size) {
		return errandService.list(kind, subjectId, ownerId, assigneeId, archived, sort, page, size);
	}

	@GetMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Get an errand", description = "Retrieves a single errand with its kind-specific payload")
	@ApiResponse(responseCode = "200", description = "Errand returned")
	@ApiResponse(responseCode = "404", description = "Errand not found")
	public ErrandResponse get(@PathVariable UUID id) {
		return errandService.get(id);
	}

	@PostMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Create an errand",
			description = "Creates an errand; owner/creator are the authenticated user, assignee optional")
	@ApiResponse(responseCode = "200", description = "Errand created")
	@ApiResponse(responseCode = "400", description = "Invalid input")
	public ErrandResponse create(@Valid @RequestBody ErrandCreateRequest request) {
		return errandService.create(request);
	}

	@PutMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Update an errand", description = "Partially updates an errand's core fields")
	@ApiResponse(responseCode = "200", description = "Errand updated")
	@ApiResponse(responseCode = "404", description = "Errand not found")
	public ErrandResponse update(@PathVariable UUID id, @Valid @RequestBody ErrandUpdateRequest request) {
		return errandService.update(id, request);
	}

	@DeleteMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete an errand",
			description = "Deletes an errand and all of its tasks, quiz link, habit state, and submissions")
	@ApiResponse(responseCode = "204", description = "Errand deleted")
	@ApiResponse(responseCode = "404", description = "Errand not found")
	public void delete(@PathVariable UUID id) {
		errandService.delete(id);
	}

	@PostMapping("/{id}/archive")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Archive an errand's current instance",
			description = "Stamps the errand's progress instance as archived. A recurring errand advances to its "
					+ "next due date (stays visible); a non-recurring one is hidden from the default list "
					+ "(re-shown under the Archived filter). Owner or ADMIN only (403 otherwise).")
	@ApiResponse(responseCode = "200", description = "Errand archived")
	@ApiResponse(responseCode = "403", description = "Not the owner and not an admin")
	@ApiResponse(responseCode = "404", description = "Errand not found")
	public ErrandResponse archive(@PathVariable UUID id) {
		return errandService.archive(id);
	}

	@PostMapping("/{id}/unarchive")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Unarchive an errand's current instance",
			description = "Makes a hidden (archived) non-recurring errand visible again. Owner or ADMIN only (403 otherwise).")
	@ApiResponse(responseCode = "200", description = "Errand unarchived")
	@ApiResponse(responseCode = "403", description = "Not the owner and not an admin")
	@ApiResponse(responseCode = "404", description = "Errand not found")
	public ErrandResponse unarchive(@PathVariable UUID id) {
		return errandService.unarchive(id);
	}

}

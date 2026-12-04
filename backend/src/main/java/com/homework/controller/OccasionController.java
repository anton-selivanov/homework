package com.homework.controller;

import com.homework.dto.paging.PagedResponse;
import com.homework.dto.occasion.OccasionResponse;
import com.homework.dto.occasion.OccasionCreateRequest;
import com.homework.dto.occasion.OccasionUpdateRequest;
import com.homework.security.RolePolicy;
import com.homework.service.occasion.OccasionService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import java.util.UUID;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.time.Instant;

/**
 * REST controller for managing schedule occasions. Served under the single base path
 * /api/occasion.
 */
@RestController
@RequestMapping("/api/occasion")
@Tag(name = "Occasions", description = "Endpoints for managing schedule occasions and calendar events")
public class OccasionController {

	private final OccasionService occasionService;

	public OccasionController(OccasionService occasionService) {
		this.occasionService = occasionService;
	}

	/**
	 * Retrieves schedule occasions, paged. Optional ?from= / ?to= ISO-8601 instants
	 * restrict the result to occasions whose window overlaps [from, to] (the weekly
	 * calendar passes one week).
	 * @return a page of OccasionResponses.
	 */
	@GetMapping
	@Operation(summary = "Get occasions (paged)",
			description = "Retrieves schedule occasions ordered by start time. Optional ?from= / ?to= ISO-8601 instants "
					+ "restrict the result to occasions overlapping that window (e.g. one calendar week). "
					+ "Paged: ?page= (0-based, default 0) and ?size= (default 10, max 100).")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved a page of occasions")
	public PagedResponse<OccasionResponse> getAllOccasions(@RequestParam(required = false) Instant from,
			@RequestParam(required = false) Instant to, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size) {
		return occasionService.getOccasions(from, to, page, size);
	}

	/**
	 * Retrieves a single occasion by ID.
	 * @param id The ID of the occasion.
	 * @return The occasion.
	 */
	@GetMapping("/{id}")
	@Operation(summary = "Get occasion by ID", description = "Retrieves a single occasion by its unique ID")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved occasion")
	@ApiResponse(responseCode = "404", description = "Occasion not found")
	public OccasionResponse getOccasionById(@PathVariable UUID id) {
		return occasionService.getOccasionById(id);
	}

	/**
	 * Creates a new schedule occasion.
	 * @param request The occasion data.
	 * @return The created OccasionResponse.
	 */
	@PostMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Create occasion", description = "Creates a new schedule occasion")
	@ApiResponse(responseCode = "200", description = "Occasion created successfully")
	@ApiResponse(responseCode = "400", description = "Invalid input")
	public OccasionResponse createOccasion(@Valid @RequestBody OccasionCreateRequest request) {
		return occasionService.createOccasion(request);
	}

	/**
	 * Updates an existing occasion.
	 * @param id The ID of the occasion to update.
	 * @param request The updated data.
	 * @return The updated OccasionResponse.
	 */
	@PutMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Update occasion", description = "Updates an existing occasion")
	@ApiResponse(responseCode = "200", description = "Occasion updated successfully")
	@ApiResponse(responseCode = "404", description = "Occasion not found")
	public OccasionResponse updateOccasion(@PathVariable UUID id, @Valid @RequestBody OccasionUpdateRequest request) {
		return occasionService.updateOccasion(id, request);
	}

	/**
	 * Deletes an occasion from the schedule.
	 * @param id The ID of the occasion to delete.
	 * @return 204 No Content on success.
	 */
	@DeleteMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete occasion", description = "Deletes an occasion from the schedule")
	@ApiResponse(responseCode = "204", description = "Occasion deleted successfully")
	@ApiResponse(responseCode = "404", description = "Occasion not found")
	public void deleteOccasion(@PathVariable UUID id) {
		occasionService.deleteOccasion(id);
	}

}

package com.homework.controller;

import com.homework.dto.errand.ErrandResponse;
import java.util.UUID;
import com.homework.security.RolePolicy;
import com.homework.service.errand.ErrandHabitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for a HABIT errand: record a completion for today.
 *
 * <p>
 * Staff-only (EDITOR/ADMIN), like the sibling errand controllers — see
 * {@link ErrandController} for the shared policy note.
 */
@RestController
@RequestMapping("/api/errand")
@Tag(name = "Errand Habit", description = "Staff-only HABIT errand: record a completion")
public class ErrandHabitController {

	private final ErrandHabitService habitService;

	public ErrandHabitController(ErrandHabitService habitService) {
		this.habitService = habitService;
	}

	@PostMapping("/{id}/habit/complete")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Complete a habit",
			description = "Records a HABIT completion for today and updates the streak")
	@ApiResponse(responseCode = "200", description = "Habit recorded")
	@ApiResponse(responseCode = "404", description = "Errand not found or not HABIT")
	public ErrandResponse completeHabit(@PathVariable UUID id, @RequestParam(required = false) UUID proofPostId) {
		return habitService.completeHabit(id, proofPostId);
	}

}

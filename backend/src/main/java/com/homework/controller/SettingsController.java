package com.homework.controller;

import com.homework.dto.account.SettingsResponse;
import com.homework.dto.account.UserSettingsRequest;
import com.homework.service.account.SettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The current user's personal settings (default subject filter, posts-page layout).
 * Available to every authenticated user; only the acting user's own settings can be read
 * or changed.
 */
@RestController
@RequestMapping("/api/settings")
@Tag(name = "Settings", description = "Personal settings for the authenticated user")
public class SettingsController {

	private final SettingsService service;

	public SettingsController(SettingsService service) {
		this.service = service;
	}

	@GetMapping
	@Operation(summary = "Get my settings",
			description = "Returns the parent flag and stored settings (null when none)")
	@ApiResponse(responseCode = "200", description = "Settings returned")
	public SettingsResponse getSettings() {
		return service.getSettings();
	}

	@PutMapping
	@Operation(summary = "Save my settings", description = "Replaces the stored personal settings")
	@ApiResponse(responseCode = "200", description = "Settings saved")
	@ApiResponse(responseCode = "400", description = "Invalid settings (e.g. layout columns out of the 1–4 range)")
	@ApiResponse(responseCode = "403", description = "Default subject is a parent subject and the user is not a parent")
	public SettingsResponse updateSettings(@Valid @RequestBody UserSettingsRequest request) {
		return service.updateSettings(request);
	}

}

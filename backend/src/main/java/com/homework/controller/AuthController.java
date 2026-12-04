package com.homework.controller;

import com.homework.dto.account.AdminResetPasswordRequest;
import com.homework.dto.account.LoginRequest;
import com.homework.dto.account.LoginResponse;
import com.homework.dto.account.PasswordResetResponse;
import com.homework.security.RolePolicy;
import com.homework.service.account.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * REST controller for authentication and account management. Handles login and
 * administrative password resets.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Endpoints for user authentication and account management")
public class AuthController {

	private final AuthService authService;

	public AuthController(AuthService authService) {
		this.authService = authService;
	}

	/**
	 * Authenticates a user and returns a JWT token.
	 */
	@PostMapping("/login")
	@Operation(summary = "User login", description = "Authenticates a user and returns a JWT token")
	@ApiResponse(responseCode = "200", description = "Successfully authenticated")
	@ApiResponse(responseCode = "401", description = "Invalid credentials")
	public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
		return ResponseEntity.ok(authService.login(request));
	}

	/**
	 * Administrative endpoint to reset any user's password.
	 */
	@PostMapping("/admin/reset-password")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Admin reset password", description = "Administrative endpoint to reset any user's password")
	@ApiResponse(responseCode = "200", description = "Password successfully reset by admin")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "User not found")
	public PasswordResetResponse resetPasswordByUsername(@Valid @RequestBody AdminResetPasswordRequest request) {
		return authService.resetPasswordByUsername(request.username(), request.newPassword());
	}

}

package com.homework.controller;

import com.homework.dto.account.AdminUserResponse;
import com.homework.dto.account.CreateUserRequest;
import com.homework.dto.account.UpdateUserRequest;
import com.homework.dto.account.UserResponse;
import com.homework.security.RolePolicy;
import com.homework.service.account.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * User account endpoints.
 *
 * <ul>
 * <li>{@code GET /api/user} — staff-only (EDITOR+) lookup for the errand owner/assignee
 * pickers.</li>
 * <li>{@code GET /api/user/all}, {@code POST /api/user}, {@code PUT /api/user/{id}} —
 * admin-only management of any account (all roles).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/user")
@Tag(name = "Users", description = "Staff user lookups and admin account management")
public class UserController {

	private final UserService service;

	public UserController(UserService service) {
		this.service = service;
	}

	@GetMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "List staff users", description = "Returns all EDITOR/ADMIN users")
	@ApiResponse(responseCode = "200", description = "Users returned")
	public List<UserResponse> listStaffUsers() {
		return service.listStaffUsers();
	}

	@GetMapping("/all")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "List all users", description = "Admin: returns every account (all roles)")
	@ApiResponse(responseCode = "200", description = "Users returned")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	public List<AdminUserResponse> listAllUsers() {
		return service.listAllUsers();
	}

	@PostMapping
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Create user", description = "Admin: creates a new account")
	@ApiResponse(responseCode = "200", description = "User created")
	@ApiResponse(responseCode = "400", description = "Invalid request or duplicate username/email")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	public AdminUserResponse createUser(@Valid @RequestBody CreateUserRequest request) {
		return service.createUser(request);
	}

	@PutMapping("/{id}")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Update user", description = "Admin: partially updates an existing account")
	@ApiResponse(responseCode = "200", description = "User updated")
	@ApiResponse(responseCode = "400", description = "Invalid request or duplicate email")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "User not found")
	public AdminUserResponse updateUser(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
		return service.updateUser(id, request);
	}

}

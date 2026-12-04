package com.homework.controller;

import com.homework.dto.subject.SubjectCreateRequest;
import com.homework.dto.subject.SubjectResponse;
import com.homework.dto.subject.SubjectUpdateRequest;
import com.homework.security.RolePolicy;
import com.homework.service.subject.SubjectService;
import java.util.UUID;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST controller for managing study subjects.
 */
@RestController
@RequestMapping("/api/subject")
@Tag(name = "Subjects", description = "Endpoints for managing study subjects")
public class SubjectController {

	private final SubjectService subjectService;

	public SubjectController(SubjectService subjectService) {
		this.subjectService = subjectService;
	}

	@GetMapping
	@Operation(summary = "Get all subjects", description = "Retrieves a list of all available study subjects")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved subjects")
	public List<SubjectResponse> getAllSubjects() {
		return subjectService.getAllSubjects();
	}

	@GetMapping("/{id}")
	@Operation(summary = "Get subject by ID", description = "Retrieves a single subject by its unique ID")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved subject")
	@ApiResponse(responseCode = "404", description = "Subject not found")
	public SubjectResponse getSubjectById(@PathVariable UUID id) {
		return subjectService.getSubjectById(id);
	}

	@GetMapping("/search")
	@Operation(summary = "Search subjects", description = "Searches for subjects by name (case-insensitive)")
	@ApiResponse(responseCode = "200", description = "Successfully retrieved search results")
	public List<SubjectResponse> searchSubjects(@RequestParam String name) {
		return subjectService.searchSubjects(name);
	}

	@PostMapping
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Create subject", description = "Creates a new study subject")
	@ApiResponse(responseCode = "200", description = "Subject created successfully")
	@ApiResponse(responseCode = "400", description = "Invalid input")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	public SubjectResponse createSubject(@Valid @RequestBody SubjectCreateRequest request) {
		return subjectService.createSubject(request);
	}

	@PutMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@Operation(summary = "Update subject", description = "Updates an existing study subject")
	@ApiResponse(responseCode = "200", description = "Subject updated successfully")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "Subject not found")
	public SubjectResponse updateSubject(@PathVariable UUID id, @Valid @RequestBody SubjectUpdateRequest request) {
		return subjectService.updateSubject(id, request);
	}

	@DeleteMapping("/{id}")
	@PreAuthorize(RolePolicy.CAN_WRITE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	@Operation(summary = "Delete subject", description = "Deletes a study subject from the system")
	@ApiResponse(responseCode = "204", description = "Subject deleted successfully")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	@ApiResponse(responseCode = "404", description = "Subject not found")
	public void deleteSubject(@PathVariable UUID id) {
		subjectService.deleteSubject(id);
	}

}

package com.homework.controller;

import com.homework.dto.audit.AuditLogResponse;
import com.homework.dto.paging.PagedResponse;
import com.homework.security.RolePolicy;
import com.homework.service.audit.AuditAction;
import com.homework.service.audit.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The admin-facing view of the append-only audit trail — who did what, and when.
 * Read-only and ADMIN-only; the trail itself is written by every write service via
 * {@link AuditService#log}.
 *
 * <ul>
 * <li>{@code GET /api/audit} — the trail, newest first, paged and filterable (action /
 * username / date window).</li>
 * <li>{@code GET /api/audit/actions} — the audited-action vocabulary, served from
 * {@link AuditAction} so the client never hard-codes the names.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/audit")
@Tag(name = "Audit Log", description = "Admin: read the append-only audit trail (who did what, and when)")
public class AuditLogController {

	private final AuditService auditService;

	public AuditLogController(AuditService auditService) {
		this.auditService = auditService;
	}

	@GetMapping
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "List audit log entries",
			description = "Admin: newest-first, paged (?page= 0-based, default 0; ?size= default 10, max 100). "
					+ "Optional filters: ?action= (exact action name), ?username= (case-insensitive substring), "
					+ "?from= / ?to= (inclusive yyyy-MM-dd local dates).")
	@ApiResponse(responseCode = "200", description = "Audit log entries returned (paged)")
	@ApiResponse(responseCode = "400", description = "Invalid from/to date")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	public PagedResponse<AuditLogResponse> list(@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "10") int size, @RequestParam(required = false) String action,
			@RequestParam(required = false) String username, @RequestParam(required = false) String from,
			@RequestParam(required = false) String to) {
		return auditService.list(page, size, action, username, from, to);
	}

	@GetMapping("/actions")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "List audit action names",
			description = "Admin: the vocabulary of audited actions (for the log view's filter dropdown)")
	@ApiResponse(responseCode = "200", description = "Action names returned")
	@ApiResponse(responseCode = "403", description = "Forbidden")
	public List<String> actions() {
		return AuditAction.all();
	}

}

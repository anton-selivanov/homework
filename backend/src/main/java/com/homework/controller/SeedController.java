package com.homework.controller;

import com.homework.dto.seed.SeedActiveRequest;
import com.homework.dto.seed.SeedActiveResponse;
import com.homework.dto.seed.SeedNewRequest;
import com.homework.dto.seed.SeedPackageSummary;
import com.homework.dto.seed.SeedMembers;
import com.homework.dto.seed.SeedRenameRequest;
import com.homework.dto.seed.SeedResult;
import com.homework.dto.seed.SeedScopeRequest;
import com.homework.dto.seed.SeedToggleRequest;
import com.homework.security.RolePolicy;
import com.homework.seed.SeedActiveService;
import com.homework.seed.SeedAdminService;
import com.homework.seed.SeedCaptureService;
import com.homework.seed.SeedPackage;
import com.homework.seed.SeedPackagesStore;
import com.homework.seed.SeedService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * The admin seeder surface: list / run / drop / import / export / delete the individual
 * seeders (seed packages). All ADMIN-only — a non-admin is rejected before the service is
 * reached (see {@code SeedControllerTest}).
 */
@RestController
@RequestMapping("/api/seed")
@Tag(name = "Seed", description = "Admin: run / drop / import / export / delete the individual seeders")
public class SeedController {

	private final SeedService seedService;

	private final SeedPackagesStore seedPackagesStore;

	private final SeedActiveService seedActiveService;

	private final SeedAdminService seedAdminService;

	private final SeedCaptureService seedCaptureService;

	public SeedController(SeedService seedService, SeedPackagesStore seedPackagesStore,
			SeedActiveService seedActiveService, SeedAdminService seedAdminService,
			SeedCaptureService seedCaptureService) {
		this.seedService = seedService;
		this.seedPackagesStore = seedPackagesStore;
		this.seedActiveService = seedActiveService;
		this.seedAdminService = seedAdminService;
		this.seedCaptureService = seedCaptureService;
	}

	@GetMapping("/active")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Get the active editable seeder",
			description = "Admin: the single seeder currently being built (null when none)")
	@ApiResponse(responseCode = "200", description = "Active seeder returned")
	public SeedActiveResponse getActive() {
		String id = seedActiveService.getActiveSeederId();
		String name = id != null ? seedPackagesStore.get(id).name() : null;
		return new SeedActiveResponse(id, name);
	}

	@PutMapping("/active")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Set (or clear) the active editable seeder",
			description = "Admin: makes one seeder the active editable target (replaces any previous); "
					+ "a blank id clears it")
	@ApiResponse(responseCode = "200", description = "Active seeder set")
	public SeedActiveResponse setActive(@RequestBody SeedActiveRequest request) {
		String id = seedActiveService.setActiveSeederId(request.id());
		String name = id != null ? seedPackagesStore.get(id).name() : null;
		return new SeedActiveResponse(id, name);
	}

	@GetMapping("/packages")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "List seeders",
			description = "Admin: lists the available seeders with their seeded state — "
					+ "seededRows (the content rows a drop would remove) and seededUsers "
					+ "(the seeder's accounts that already exist; never dropped)")
	@ApiResponse(responseCode = "200", description = "Seeders listed")
	public List<SeedPackageSummary> listPackages() {
		String activeId = seedActiveService.getActiveSeederId();
		return seedPackagesStore.list()
			.stream()
			.map(seedPackage -> new SeedPackageSummary(seedPackage, seedService.seededRows(seedPackage.id()),
					seedService.seededUsers(seedPackage), seedPackage.entityCount(),
					activeId != null && activeId.equals(seedPackage.id()), seedPackagesStore.scope(seedPackage.id())))
			.toList();
	}

	@GetMapping("/packages/{id}")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Get one seeder", description = "Admin: reads one seeder by id")
	@ApiResponse(responseCode = "200", description = "Seeder read")
	public SeedPackage getPackage(@PathVariable String id) {
		return seedPackagesStore.get(id);
	}

	@PostMapping("/packages/{id}/toggle")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Toggle an entity in / out of a seeder",
			description = "Admin: adds (capturing its forward closure) or removes (pruning orphaned "
					+ "forward refs) one entity — post / subject / occasion / quiz / errand / user")
	@ApiResponse(responseCode = "200", description = "Seeder updated")
	public SeedPackage togglePackage(@PathVariable("id") String seederId, @RequestBody SeedToggleRequest request) {
		// add captures the live entity by id; remove prunes the stored seed row by name.
		return request.add() ? seedCaptureService.add(seederId, request.kind(), request.id(), request.name())
				: seedCaptureService.remove(seederId, request.kind(), request.name());
	}

	@GetMapping("/packages/{id}/members")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "List a seeder's captured members",
			description = "Admin: the membership set (per-kind keys) the detail-page toggle reads")
	@ApiResponse(responseCode = "200", description = "Members listed")
	public SeedMembers membersPackage(@PathVariable String id) {
		return seedCaptureService.members(id);
	}

	@PostMapping("/packages/{id}/run")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Run one seeder", description = "Admin: applies one seeder (idempotent)")
	@ApiResponse(responseCode = "200", description = "Seeder applied")
	public SeedResult runPackage(@PathVariable String id) {
		return seedService.run(seedPackagesStore.get(id), seedPackagesStore.baseDir(id));
	}

	@PostMapping("/packages/{id}/drop")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Drop one seeder", description = "Admin: removes one seeder's content (idempotent)")
	@ApiResponse(responseCode = "200", description = "Seeder content dropped")
	public SeedResult dropPackage(@PathVariable String id) {
		seedPackagesStore.get(id);
		return seedService.drop(id);
	}

	@GetMapping("/packages/{id}/export")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Export one seeder", description = "Admin: downloads the seeder as a JSON file")
	@ApiResponse(responseCode = "200", description = "Seeder exported")
	public ResponseEntity<byte[]> exportPackage(@PathVariable String id) {
		boolean packaged = seedPackagesStore.isPackaged(id);
		byte[] bytes = seedPackagesStore.export(id);
		return ResponseEntity.ok()
			.header(HttpHeaders.CONTENT_DISPOSITION,
					"attachment; filename=\"" + id + (packaged ? ".zip" : ".json") + "\"")
			.contentType(packaged ? MediaType.parseMediaType("application/zip") : MediaType.APPLICATION_JSON)
			.body(bytes);
	}

	@PostMapping("/packages/import")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Import a seeder",
			description = "Admin: creates or replaces a seeder from a JSON body or zip archive. "
					+ "Optional ?scope=public|private chooses the folder (default private)")
	@ApiResponse(responseCode = "200", description = "Seeder saved")
	public SeedPackage importPackage(@RequestBody byte[] body, @RequestParam(required = false) String scope) {
		return seedPackagesStore.importBytes(body, scope);
	}

	@PostMapping("/packages/new")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Create a new (empty) seeder",
			description = "Admin: creates a fresh empty seeder with a generated id and a default name. "
					+ "Optional scope=public|private chooses the folder (default private)")
	@ApiResponse(responseCode = "200", description = "Seeder created")
	public SeedPackage createPackage(@RequestBody(required = false) SeedNewRequest request) {
		String name = request != null ? request.name() : null;
		String scope = request != null ? request.scope() : null;
		return seedAdminService.create(name, null, scope);
	}

	@PostMapping("/packages/{id}/copy")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Copy a seeder",
			description = "Admin: duplicates a seeder as a new one (id <id>-copy, name '<name> copy')")
	@ApiResponse(responseCode = "200", description = "Seeder copied")
	public SeedPackage copyPackage(@PathVariable String id) {
		return seedAdminService.copy(id);
	}

	@PutMapping("/packages/{id}/rename")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Rename a seeder",
			description = "Admin: changes a seeder's visible name (its id / seeded rows are unchanged)")
	@ApiResponse(responseCode = "200", description = "Seeder renamed")
	public SeedPackage renamePackage(@PathVariable String id, @RequestBody SeedRenameRequest request) {
		return seedAdminService.rename(id, request.name());
	}

	@PutMapping("/packages/{id}/scope")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Move a seeder between scopes",
			description = "Admin: moves a seeder to the public or private folder (public may be committed "
					+ "to git and shared; private stays local). Its id and seeded rows are unchanged")
	@ApiResponse(responseCode = "200", description = "Seeder moved")
	public SeedPackage movePackage(@PathVariable String id, @RequestBody SeedScopeRequest request) {
		return seedAdminService.move(id, request.scope());
	}

	@DeleteMapping("/packages/{id}")
	@PreAuthorize(RolePolicy.ADMIN_ONLY)
	@Operation(summary = "Delete a seeder", description = "Admin: deletes a seeder file")
	@ApiResponse(responseCode = "204", description = "Seeder deleted")
	public ResponseEntity<Void> deletePackage(@PathVariable String id) {
		seedAdminService.delete(id);
		return ResponseEntity.noContent().build();
	}

}
